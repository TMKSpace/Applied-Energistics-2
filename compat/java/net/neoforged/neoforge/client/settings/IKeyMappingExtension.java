/*
 * Файл nfcompat. Расширение ванильного `KeyMapping` (API NeoForge).
 *
 * NeoForge добавляет к `KeyMapping` контекст конфликта (в игре / в GUI) и модификатор
 * (Ctrl/Shift/Alt), чтобы одна и та же клавиша могла делать разное в разных местах.
 * Классы `KeyConflictContext`/`KeyModifier` у нас уже есть, а вот сам интерфейс и его
 * реализация в `KeyMapping` - нет; аддоны зовут `setKeyConflictContext(...)` напрямую
 * (так делает ExtendedAE для своих хоткеев) и падают с NoSuchMethodError.
 *
 * Реализация - `nfcompat.mixin.client.KeyMappingMixin`: поля контекста и модификатора
 * добавляются прямо в `KeyMapping`.
 */
package net.neoforged.neoforge.client.settings;

import com.mojang.blaze3d.platform.InputConstants;

public interface IKeyMappingExtension {
    /** {@return текущий контекст конфликта клавиши (по умолчанию UNIVERSAL)} */
    KeyConflictContext getKeyConflictContext();

    /** Задать контекст: горячая клавиша активна только там, где контекст активен. */
    void setKeyConflictContext(KeyConflictContext context);

    /** {@return модификатор клавиши (Ctrl/Shift/Alt или NONE)} */
    KeyModifier getKeyModifier();

    /** Задать модификатор и саму клавишу одной операцией (как в NeoForge). */
    void setKeyModifierAndCode(KeyModifier modifier, InputConstants.Key key);

    /**
     * {@return true, если нажата именно эта клавиша, её контекст активен и модификатор
     * нажат}. NeoForge использует это в своих проверках вместо ванильного `isDown`.
     */
    boolean isActiveAndMatches(InputConstants.Key keyCode);
}
