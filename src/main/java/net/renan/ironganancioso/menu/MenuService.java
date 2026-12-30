package net.renan.ironganancioso.menu;

import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.renan.ironganancioso.Ironganancioso;
import net.renan.ironganancioso.Network;
import net.renan.ironganancioso.cleaner.CleanerPage;
import net.renan.ironganancioso.containers.BlocksPage;
import net.renan.ironganancioso.dimensions.DimensionsPage;
import net.renan.ironganancioso.itemdrop.DeliveryPage;
import net.renan.ironganancioso.itemdrop.DropPage;
import net.renan.ironganancioso.rewards.RewardPage;
import net.renan.ironganancioso.xp.XpItemPage;
import net.renan.ironganancioso.xp.XpPage;

import java.util.List;

@Mod.EventBusSubscriber
public final class MenuService {
    private static final String COMMAND = "ironganancioso";
    private static final List<MenuPage> PAGES = List.of(XpPage.PAGE, XpItemPage.PAGE, DropPage.PAGE, BlocksPage.PAGE,
            CleanerPage.PAGE, DimensionsPage.PAGE, DeliveryPage.PAGE, RewardPage.PAGE);

    private MenuService() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(COMMAND)
                .requires(source -> source.hasPermission(Ironganancioso.OWNER_PERMISSION_LEVEL))
                .executes(context -> {
                    show(context.getSource().getPlayerOrException(), PAGES.get(0), "", true);
                    return 1;
                }));
    }

    public static void handle(ServerPlayer admin, MenuAction request) {
        if (!admin.hasPermissions(Ironganancioso.OWNER_PERMISSION_LEVEL))
            return;
        for (MenuPage page : PAGES)
            if (page.tab().id().equals(request.page()))
                show(admin, page, request.action().isEmpty() ? "" : run(admin, page, request), false);
    }

    private static String run(ServerPlayer admin, MenuPage page, MenuAction request) {
        Menu.Action action = build(admin, page).action(request.action());
        if (action == null)
            return "§eEssa opção mudou enquanto o menu estava aberto. A tela foi atualizada.";
        try {
            String result = action.run(new Form(request.values(), admin));
            Ironganancioso.LOGGER.info("[Menu] {}: {}/{}", admin.getGameProfile().getName(), page.tab().id(), request.action());
            return result;
        } catch (IllegalArgumentException e) {
            return "§c" + e.getMessage();
        }
    }

    private static Menu build(ServerPlayer admin, MenuPage page) {
        Menu menu = new Menu();
        page.body().accept(menu, admin);
        return menu;
    }

    private static void show(ServerPlayer admin, MenuPage page, String message, boolean open) {
        List<MenuView.Tab> tabs = PAGES.stream().map(MenuPage::tab).toList();
        Network.send(admin, new MenuView(open, page.tab().id(), tabs, build(admin, page).rows, message));
    }
}
