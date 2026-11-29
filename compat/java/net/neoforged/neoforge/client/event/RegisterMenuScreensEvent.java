/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.client.event;

import java.util.Map;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import nfcompat.client.ScreenConstructor;
import org.jetbrains.annotations.ApiStatus;

/**
 * Событие «зарегистрируй экраны для меню».
 * <p>
 * Отличие от NeoForge (важно): параметр {@code register} — наш публичный
 * {@link ScreenConstructor}, а не ванильный package-private
 * {@code MenuScreens.ScreenConstructor}. Внутри он разворачивается в ванильный
 * (см. конструктор карты), поэтому аддонам не нужен свой accesswidener.
 * <p>
 * Цена: NeoForge-овые аддоны, скомпилированные под дескриптор
 * {@code register(MenuType, MenuScreens$ScreenConstructor)}, по этой перегрузке
 * слинковаться не смогут — им нужна перекомпиляция против шима.
 */
public class RegisterMenuScreensEvent extends Event implements IModBusEvent {
    private final Map<MenuType<?>, MenuScreens.ScreenConstructor<?, ?>> registeredScreens;

    @ApiStatus.Internal
    public RegisterMenuScreensEvent(Map<MenuType<?>, MenuScreens.ScreenConstructor<?, ?>> registeredScreens) {
        this.registeredScreens = registeredScreens;
    }

    public <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(
            MenuType<? extends M> menuType, ScreenConstructor<M, U> screenConstructor) {
        if (registeredScreens.containsKey(menuType)) {
            throw new IllegalStateException("Duplicate attempt to register screen: " + BuiltInRegistries.MENU.getKey(menuType));
        }
        // Метод-референс компилируется в анонимную реализацию ванильного интерфейса:
        // шим видит ванильный тип через свой accesswidener, аддон — нет и не должен.
        // Явная локальная переменная нужна потому, что в `put` тип параметра — с
        // wildcard'ами (`ScreenConstructor<?, ?>`), а метод-референс требует конкретных
        // M/U, чтобы вывести сигнатуру SAM.
        MenuScreens.ScreenConstructor<M, U> vanilla = screenConstructor::create;
        registeredScreens.put(menuType, vanilla);
    }
}
