use oneclient_db::dao::{bundle as bundle_dao, cluster as cluster_dao};

use crate::LauncherResult;
use crate::state::LauncherState;
use oneclient_common::domain::GameLoader;
use oneclient_common::version::format_mc_version;

use oneclient_cluster::CreateClusterOptions;
use oneclient_cluster::{Cluster, ONLY_LOADER, ONLY_MC_VERSION, is_offered};

#[tracing::instrument(skip(state))]
pub async fn ensure_from_bundles(state: &LauncherState) -> LauncherResult<Vec<Cluster>> {
    let groups = bundle_dao::list_distinct_version_loaders(&state.services.db).await?;
    let mut created = Vec::new();

    for group in groups {
        let Some(loader) = GameLoader::from_repr(group.mc_loader as u8) else {
            tracing::warn!(
                mc_version = %group.mc_version,
                mc_loader = group.mc_loader,
                "skipping bundle group with unknown loader"
            );
            continue;
        };

        if !is_offered(&group.mc_version, loader) {
            continue;
        }

        if cluster_dao::find_by_version_loader(
            &state.services.db,
            &group.mc_version,
            group.mc_loader,
        )
        .await?
        .is_some()
        {
            continue;
        }

        let mc_version = group.mc_version.clone();
        let name = format!("{mc_version} {loader}");
        let global = state.settings.read().global_game_settings.clone();
        match state
            .clusters
            .create_provisioned(
                &global,
                CreateClusterOptions::new(name, mc_version.clone(), loader),
            )
            .await
        {
            Ok(Some(cluster)) => {
                tracing::info!(
                    cluster_id = cluster.id,
                    mc_version = %cluster.mc_version,
                    loader = %cluster.mc_loader,
                    "created cluster from bundle catalog"
                );
                created.push(cluster);
            }
            Ok(None) => {}
            Err(err) => {
                tracing::warn!(
                    mc_version = %mc_version,
                    loader = %loader,
                    error = %err,
                    "failed to create cluster for bundle group"
                );
            }
        }
    }

    Ok(created)
}

/// Whatever loader the manifest curates, the offered version is Forge
fn provisioned_loader(mc_version: &str) -> Option<GameLoader> {
    (mc_version == ONLY_MC_VERSION).then_some(ONLY_LOADER)
}

#[tracing::instrument(skip(state))]
pub async fn ensure_from_versions(state: &LauncherState) -> LauncherResult<Vec<Cluster>> {
    let metadata = state
        .versions
        .metadata(&state.services.requester.config().meta_url_base)
        .await;
    let mut created = Vec::new();

    for entry in metadata {
        let Some(minor) = entry.minor_version else {
            continue;
        };
        let mc_version = format_mc_version(entry.major_version, minor, entry.patch_version);

        if let Some(loader) = provisioned_loader(&mc_version) {
            created.extend(provision(state, &mc_version, loader).await?);
        }
    }

    Ok(created)
}

async fn provision(
    state: &LauncherState,
    mc_version: &str,
    loader: GameLoader,
) -> LauncherResult<Option<Cluster>> {
    if cluster_dao::find_by_version_loader(&state.services.db, mc_version, loader as i64)
        .await?
        .is_some()
    {
        return Ok(None);
    }

    let name = format!("{mc_version} {loader}");
    let global = state.settings.read().global_game_settings.clone();
    match state
        .clusters
        .create_provisioned(
            &global,
            CreateClusterOptions::new(name, mc_version.to_string(), loader),
        )
        .await
    {
        Ok(Some(cluster)) => {
            tracing::info!(
                cluster_id = cluster.id,
                mc_version = %cluster.mc_version,
                loader = %cluster.mc_loader,
                "created cluster from versions manifest"
            );
            Ok(Some(cluster))
        }
        Ok(None) => Ok(None),
        Err(err) => {
            tracing::warn!(
                mc_version = %mc_version,
                loader = %loader,
                error = %err,
                "failed to create cluster for versions entry"
            );
            Ok(None)
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_offered_version_is_forge() {
        assert_eq!(provisioned_loader("1.8.9"), Some(GameLoader::Forge));
    }

    #[test]
    fn other_versions_are_not_provisioned() {
        assert_eq!(provisioned_loader("1.21.11"), None);
        assert!(!is_offered("1.8.9", GameLoader::Ornithe));
        assert!(!is_offered("1.21.11", GameLoader::Forge));
    }
}
