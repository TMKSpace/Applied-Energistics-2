/*
 * Файл nfcompat. Заглушка `PartEntity` (API NeoForge).
 *
 * В NeoForge это абстрактный класс-сущность, привязанный к «родителю» (лапы дракона
 * и т.п.). Нам он нужен только как ТИП: ExtendedAE объявляет
 * `Collection<? extends PartEntity<?>> dragonParts()` в своём DisplayServerLevel и
 * возвращает пустую коллекцию. Никто его не инстанцирует и не наследует.
 *
 * Поэтому здесь интерфейс, а не класс: реализовывать десяток абстрактных методов
 * `Entity` ради типа возврата бессмысленно. Если какому-то аддону понадобится
 * настоящая иерархия - переделаем в абстрактный класс.
 */
package net.neoforged.neoforge.entity;

import net.minecraft.world.entity.Entity;

public interface PartEntity<T extends Entity> {
    /** {@return сущность-владелец, к которой привязана эта часть} */
    T getParent();
}