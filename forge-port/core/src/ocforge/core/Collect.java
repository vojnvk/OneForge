package ocforge.core;

import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinErrorHandler;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Test aid: keeps the game starting past mixins that do not fit Forge and lists them. */
public class Collect implements IMixinErrorHandler {
    public ErrorAction onPrepareError(IMixinConfig config, Throwable th, IMixinInfo mixin, ErrorAction action) { return say("PREPARE", mixin, th); }
    public ErrorAction onApplyError(String target, Throwable th, IMixinInfo mixin, ErrorAction action) { return say("APPLY " + target, mixin, th); }
    private static ErrorAction say(String what, IMixinInfo mixin, Throwable th) {
        Boot.LOG.error("MIXINFAIL " + what + " | " + mixin.getConfig().getName() + ":" + mixin.getName() + " | " + th);
        return ErrorAction.WARN;
    }
}
