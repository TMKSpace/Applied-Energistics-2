/*
 * Часть nfcompat. Публичная замена ванильному `MenuScreens.ScreenConstructor`.
 *
 * В MC 26.3 `MenuScreens.ScreenConstructor` — package-private интерфейс, а NeoForge
 * выносит его наружу своим accesstransformer'ом: аддоны спокойно пишут
 * `event.register(TYPE, MyScreen::new)`. На Fabric эквивалента нет, поэтому без такой
 * замены каждому аддону приходится тащить свой accesswidener только ради того, чтобы
 * javac увидел тип параметра у `RegisterMenuScreensEvent#register`.
 *
 * Шим принимает ЭТОТ интерфейс и внутри адаптирует его к ванильному (метод-референс
 * `screenConstructor::create`), так что accesswidener на ванильный тип нужен только
 * самому шиму.
 */
package nfcompat.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Функциональное описание конструктора экрана меню — ровно та же сигнатура, что у
 * `MenuScreens.ScreenConstructor#create`.
 *
 * @param <M> тип меню
 * @param <U> тип экрана
 */
@FunctionalInterface
public interface ScreenConstructor<M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> {

    U create(M menu, Inventory inventory, Component title);

}
