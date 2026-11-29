package nfcompat.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.IKeyMappingExtension;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin implements IKeyMappingExtension {

    @Shadow
    protected InputConstants.Key key;

    /** Контекст конфликта (NeoForge: по умолчанию UNIVERSAL). */
    @Unique
    private KeyConflictContext nfcompat$conflictContext = KeyConflictContext.UNIVERSAL;

    /** Модификатор клавиши (NeoForge: по умолчанию NONE). */
    @Unique
    private KeyModifier nfcompat$keyModifier = KeyModifier.NONE;

    public InputConstants.Key getKey() {
        return key;
    }

    @Override
    public KeyConflictContext getKeyConflictContext() {
        return nfcompat$conflictContext;
    }

    @Override
    public void setKeyConflictContext(KeyConflictContext context) {
        this.nfcompat$conflictContext = context == null ? KeyConflictContext.UNIVERSAL : context;
    }

    @Override
    public KeyModifier getKeyModifier() {
        return nfcompat$keyModifier;
    }

    @Override
    public void setKeyModifierAndCode(KeyModifier modifier, InputConstants.Key key) {
        this.nfcompat$keyModifier = modifier == null ? KeyModifier.NONE : modifier;
        ((KeyMapping) (Object) this).setKey(key);
    }

    @Override
    public boolean isActiveAndMatches(InputConstants.Key keyCode) {
        if (keyCode == null || !keyCode.equals(key)) {
            return false;
        }
        return nfcompat$conflictContext.isActive() && nfcompat$keyModifier.isActive(nfcompat$conflictContext);
    }
}
