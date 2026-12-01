//! The converted OneClient mods travel as a zip appended to the launcher's own
//! executable. They are unpacked once per pack and switched on for the offered
//! cluster; a build without the zip leaves everything alone

use std::path::{Path, PathBuf};
use std::sync::LazyLock;

use oneclient_common::domain::ContentType;
use oneclient_common::paths;
use oneclient_content::packages::{PackageStore, cache_local_file, exclusive_package_mutation_guard};
use oneclient_db::dao::artifact as artifact_dao;
use tokio::sync::Mutex;

use crate::LauncherResult;
use crate::clusters::Cluster;
use crate::state::LauncherState;

const PREFIX: &str = "oneforge/";
const ID_ENTRY: &str = "oneforge/pack.id";

static UNPACKING: LazyLock<Mutex<()>> = LazyLock::new(Mutex::default);

fn root() -> LauncherResult<PathBuf> {
    Ok(paths::data_dir()?.join(oneclient_content::bundles::FORGE_PACK_DIR))
}

async fn read_id(root: &Path) -> Option<String> {
    let id = polyio::read_to_string(root.join("pack.id")).await.ok()?;
    Some(id.trim().to_string())
}

/// `None` for an executable without a pack
async fn payload_id(payload: &Path) -> Option<String> {
    let mut entries = polyio::ZipEntryCursor::open(payload, |name| name == ID_ENTRY)
        .await
        .ok()?;
    let id = String::from_utf8(entries.read(ID_ENTRY).await.ok()?).ok()?;
    Some(id.trim().to_string())
}

/// Unpacks this executable's pack unless the same one is already there
pub async fn unpack() -> LauncherResult<()> {
    match std::env::current_exe() {
        Ok(exe) => unpack_from(&exe).await,
        Err(err) => {
            tracing::warn!("could not find the launcher executable: {err}");
            Ok(())
        }
    }
}

async fn unpack_from(payload: &Path) -> LauncherResult<()> {
    let _guard = UNPACKING.lock().await;
    let Some(id) = payload_id(payload).await else {
        return Ok(());
    };
    let root = root()?;
    if read_id(&root).await.as_deref() == Some(id.as_str()) {
        return Ok(());
    }

    tracing::info!(id, "unpacking the OneClient mods");
    let staging = root.with_extension("new");
    polyio::remove_dir_all(&staging).await.ok();
    polyio::create_dir_all(&staging).await?;
    polyio::extract_zip_filtered(
        payload.to_path_buf(),
        staging.clone(),
        Some(|name: &str| name.starts_with(PREFIX) && !name.ends_with('/')),
        Some(|name: &str| name.trim_start_matches(PREFIX).to_string()),
    )
    .await?;

    polyio::create_dir_all(&root).await?;
    // The id goes away first and comes back last so a stop in between unpacks again
    std::fs::remove_file(root.join("pack.id")).ok();
    for dir in ["jars", "boot", "mods"] {
        let target = root.join(dir);
        if target.exists() {
            std::fs::remove_dir_all(&target)?;
        }
        std::fs::rename(staging.join(dir), target)?;
    }
    std::fs::rename(staging.join("pack.id"), root.join("pack.id"))?;
    polyio::remove_dir_all(&staging).await.ok();
    Ok(())
}

/// Makes the cluster run the unpacked mods and returns the JVM arguments they
/// need, or `None` when there are none
pub async fn apply(state: &LauncherState, cluster: &Cluster) -> LauncherResult<Option<String>> {
    if !cluster.is_offered() {
        return Ok(None);
    }
    unpack().await?;
    apply_unpacked(state, cluster).await
}

async fn apply_unpacked(
    state: &LauncherState,
    cluster: &Cluster,
) -> LauncherResult<Option<String>> {
    let root = root()?;
    if read_id(&root).await.is_none() {
        return Ok(None);
    }

    let ctx = state.services.content();
    let _guard = exclusive_package_mutation_guard().await;

    let mut ours = Vec::new();
    for path in jars_in(&root.join("mods"))? {
        let row = cache_local_file(&path, ContentType::Mod, &ctx).await?;
        ours.push((row.hash, file_name(&path)));
    }

    let linked = PackageStore::list_linked_artifacts(cluster.id, &ctx).await?;

    // Once: anything else in the instance was picked for a plain Forge and
    // would clash with the converted set. Mods the player adds later stay on
    let marker = root.join(format!("applied-{}", cluster.id));
    if !marker.exists() {
        let others: Vec<String> = linked
            .iter()
            .filter(|info| info.enabled && info.content_type == ContentType::Mod)
            .filter(|info| !ours.iter().any(|(hash, _)| *hash == info.hash))
            .map(|info| info.hash.clone())
            .collect();
        tracing::info!(count = others.len(), "switching off the instance's other mods");
        PackageStore::disable_artifacts(cluster.id, &others, &[], &ctx).await?;
    }

    // An older copy of ours would end up under the same file name
    for info in &linked {
        let replaced = ours
            .iter()
            .any(|(hash, name)| *name == info.cluster_file_name && *hash != info.hash);
        if replaced {
            artifact_dao::unlink_cluster_artifact(&ctx.db, cluster.id, &info.hash).await?;
        }
    }

    for (hash, name) in &ours {
        PackageStore::link_by_hash(hash, cluster.id, Some(name), &ctx).await?;
        PackageStore::set_artifact_enabled_to(cluster.id, hash, true, &ctx).await?;
    }
    std::fs::write(&marker, b"")?;

    Ok(Some(jvm_args(&root)?))
}

fn jvm_args(root: &Path) -> LauncherResult<String> {
    let boot: Vec<String> = jars_in(&root.join("boot"))?
        .iter()
        .map(|path| path.display().to_string())
        .collect();
    let separator = if cfg!(windows) { ";" } else { ":" };
    Ok(format!(
        "\"-Xbootclasspath/a:{}\" \"-Docforge.dir={}\"",
        boot.join(separator),
        root.display()
    ))
}

fn file_name(path: &Path) -> String {
    path.file_name()
        .map(|name| name.to_string_lossy().into_owned())
        .unwrap_or_default()
}

fn jars_in(dir: &Path) -> LauncherResult<Vec<PathBuf>> {
    let mut jars: Vec<PathBuf> = std::fs::read_dir(dir)?
        .filter_map(|entry| entry.ok().map(|entry| entry.path()))
        .filter(|path| path.extension().is_some_and(|ext| ext == "jar"))
        .collect();
    jars.sort();
    Ok(jars)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::clusters::CreateClusterOptions;
    use oneclient_common::domain::GameLoader;

    fn crc32(data: &[u8]) -> u32 {
        !data.iter().fold(!0u32, |crc, byte| {
            (0..8).fold(crc ^ u32::from(*byte), |c, _| {
                (c >> 1) ^ (0xEDB8_8320 & (0u32.wrapping_sub(c & 1)))
            })
        })
    }

    /// A fake executable with a stored zip appended the way the release does it
    fn exe_with(entries: &[(&str, &[u8])]) -> Vec<u8> {
        let mut out = vec![b'M'; 5000];
        let mut central = Vec::new();
        for (name, data) in entries {
            let offset = out.len() as u32;
            let mut common = Vec::new();
            common.extend([20, 0, 0, 0, 0, 0, 0, 0, 0x21, 0]);
            common.extend(crc32(data).to_le_bytes());
            common.extend((data.len() as u32).to_le_bytes());
            common.extend((data.len() as u32).to_le_bytes());
            common.extend((name.len() as u16).to_le_bytes());
            common.extend(0u16.to_le_bytes());
            out.extend(b"PK\x03\x04");
            out.extend(&common);
            out.extend(name.as_bytes());
            out.extend(*data);
            central.extend(b"PK\x01\x02\x14\x00");
            central.extend(&common);
            central.extend([0; 10]);
            central.extend(offset.to_le_bytes());
            central.extend(name.as_bytes());
        }
        let start = out.len() as u32;
        out.extend(&central);
        out.extend(b"PK\x05\x06\0\0\0\0");
        out.extend((entries.len() as u16).to_le_bytes());
        out.extend((entries.len() as u16).to_le_bytes());
        out.extend((central.len() as u32).to_le_bytes());
        out.extend(start.to_le_bytes());
        out.extend([0, 0]);
        out
    }

    fn pack(id: &str, core: &[u8]) -> Vec<u8> {
        exe_with(&[
            ("oneforge/jars/a.jar", b"a"),
            ("oneforge/boot/asm.jar", b"asm"),
            ("oneforge/mods/OneClientForge.jar", core),
            ("oneforge/pack.id", id.as_bytes()),
        ])
    }

    #[tokio::test]
    async fn the_pack_in_the_executable_is_installed_once_and_upgraded() {
        let state = crate::dev::ephemeral_state().await.unwrap();
        let global = state.settings.read().global_game_settings.clone();
        let cluster = state
            .clusters
            .create(&global, CreateClusterOptions::new("p", "1.8.9", GameLoader::Forge))
            .await
            .unwrap();
        let ctx = state.services.content();
        let dir = polyio::testing::ScratchDir::new("forge-pack");
        let exe = dir.path().join("OneForge.exe");

        std::fs::write(&exe, vec![b'M'; 5000]).unwrap();
        unpack_from(&exe).await.unwrap();
        assert_eq!(apply_unpacked(&state, &cluster).await.unwrap(), None);

        let other = dir.path().join("other.jar");
        std::fs::write(&other, b"other").unwrap();
        PackageStore::import_local_file(&other, None, ContentType::Mod, cluster.id, &ctx)
            .await
            .unwrap();

        std::fs::write(&exe, pack("1", b"one")).unwrap();
        unpack_from(&exe).await.unwrap();
        let args = apply_unpacked(&state, &cluster).await.unwrap().unwrap();
        assert!(args.contains("asm.jar") && args.contains("-Docforge.dir="));
        assert_eq!(std::fs::read(root().unwrap().join("jars/a.jar")).unwrap(), b"a");
        let on = |list: &[oneclient_content::packages::LinkedArtifactInfo]| {
            let mut names: Vec<String> = list
                .iter()
                .filter(|info| info.enabled)
                .map(|info| info.cluster_file_name.clone())
                .collect();
            names.sort();
            names
        };
        let linked = PackageStore::list_linked_artifacts(cluster.id, &ctx).await.unwrap();
        assert_eq!(on(&linked), ["OneClientForge.jar"]);

        // A mod the player turns on afterwards survives the next launch and an upgrade
        let hash = linked
            .iter()
            .find(|info| info.cluster_file_name == "other.jar")
            .unwrap()
            .hash
            .clone();
        PackageStore::set_artifact_enabled_to(cluster.id, &hash, true, &ctx)
            .await
            .unwrap();
        std::fs::write(&exe, pack("2", b"two")).unwrap();
        unpack_from(&exe).await.unwrap();
        apply_unpacked(&state, &cluster).await.unwrap().unwrap();
        let linked = PackageStore::list_linked_artifacts(cluster.id, &ctx).await.unwrap();
        assert_eq!(on(&linked), ["OneClientForge.jar", "other.jar"]);
        assert_eq!(linked.len(), 2);
    }
}
