/*
 * Класс nfcompat. Заглушка <ингредиент с точным набором компонентов> для аддонов.
 *
 * Зачем: Glodium (`com.glodblock.github.glodium.recipe.stack.IngredientStack`) зовёт
 * `DataComponentIngredient.of(boolean, DataComponentMap, ItemLike)`, чтобы получить
 * `Ingredient` из стека вместе с его компонентами. Класса в шиме не было, из-за чего
 * аддон не компилировался.
 *
 * ВАЖНО (почему это не наследник `Ingredient`, как в NeoForge):
 *   В NeoForge 26.1 `Ingredient` ещё был обычным (не final) классом с механизмом
 *   кастомных ингредиентов (`ICustomIngredient`), поэтому `DataComponentIngredient`
 *   мог быть его наследником и переопределять `test(ItemStack)`.
 *   В MC 26.3 `Ingredient` объявлен `public final class`, а механизм кастомных
 *   ингредиентов убран вовсе (в ваниле остались только `Ingredient` и
 *   `PotionIngredient`, который является `Predicate<ItemStack>`, а НЕ `Ingredient`).
 *   Значит наследником быть не может физически; повторяем подход соседнего
 *   `DifferenceIngredient` - утилитарный класс с фабрикой, возвращающей `Ingredient`.
 *
 * TODO(шим): компонентное сопоставление сейчас не работает - возвращаемый ингредиент
 *   сравнивает только предмет (`HolderSet`), без `DataComponentMap`. Это осознанное
 *   упрощение: строгий матч по компонентам в 26.3 можно сделать только через
 *   собственный тип ингредиента в реестре (`Ingredient`-совместимый) либо через
 *   миксин в `Ingredient#test` - отдельная работа, для компиляции аддонов не нужна.
 *   Регистрацию типа ингредиента в реестре (как в NeoForge 26.x: свой
 *   `MapCodec`/`StreamCodec` + запись в реестр типов ингредиентов) не делаем -
 *   в MC 26.3 такого реестра нет, точка расширения убрана вендоровским кодом.
 */
package net.neoforged.neoforge.common.crafting;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

public final class DataComponentIngredient {

    private DataComponentIngredient() {
        // NO-OP
    }

    /**
     * Фабрика в стиле NeoForge: ингредиент из одного предмета и его компонентов.
     *
     * @param strict     точное совпадение всего набора компонентов (в NeoForge -
     *                   `DataComponentMap#equals`, иначе - только проверка указанных)
     * @param components компоненты, которые должны быть у стека
     * @param item       предмет ингредиента
     */
    public static Ingredient of(boolean strict, DataComponentMap components, ItemLike item) {
        Objects.requireNonNull(item, "item");
        return of(strict, components, new ItemLike[] { item });
    }

    /**
     * Фабрика для случая, когда предмет уже держателем: `ItemStackTemplate#item()`
     * возвращает `Holder<Item>`, а `Holder` не является `ItemLike` (в NeoForge 26.1
     * под это был отдельный overload).
     */
    public static Ingredient of(boolean strict, DataComponentMap components, Holder<Item> item) {
        Objects.requireNonNull(item, "item");
        return Ingredient.of(HolderSet.direct(item));
    }

    /**
     * Фабрика в стиле NeoForge для нескольких предметов.
     *
     * <p>Параметры `strict` и `components` пока в результат не попадают (см. TODO в
     * шапке файла): в 26.3 ванильный `Ingredient` не умеет хранить компоненты.
     */
    public static Ingredient of(boolean strict, DataComponentMap components, ItemLike... items) {
        Objects.requireNonNull(items, "items");
        List<Holder<Item>> holders = new ArrayList<>(items.length);
        for (var item : items) {
            holders.add(Objects.requireNonNull(item, "item").asItem().builtInRegistryHolder());
        }
        return Ingredient.of(HolderSet.direct(holders));
    }

    /**
     * Проверка <стек подходит под компоненты> - то, что в NeoForge делал
     * `DataComponentIngredient#test(ItemStack)`. Оставлено публичным, чтобы аддоны,
     * которым нужен именно строгий матч, могли проверить компоненты сами, не полагаясь
     * на урезанный `Ingredient` из {@link #of}.
     *
     * @param stack      проверяемый стек
     * @param strict     true - набор компонентов стека должен полностью совпадать
     *                   с `components`; false - достаточно, чтобы совпали указанные
     * @param components ожидаемые компоненты
     */
    public static boolean test(ItemStack stack, boolean strict, DataComponentMap components) {
        Objects.requireNonNull(stack, "stack");
        Objects.requireNonNull(components, "components");
        if (components.isEmpty()) {
            return true;
        }
        if (strict) {
            return stack.getComponents().equals(components);
        }
        for (TypedDataComponent<?> expected : components) {
            Object actual = stack.get(expected.type());
            if (!Objects.equals(actual, expected.value())) {
                return false;
            }
        }
        return true;
    }
}
