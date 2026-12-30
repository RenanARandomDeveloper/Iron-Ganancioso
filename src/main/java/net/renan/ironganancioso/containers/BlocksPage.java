package net.renan.ironganancioso.containers;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.registries.ForgeRegistries;
import net.renan.ironganancioso.core.RuleData;
import net.renan.ironganancioso.menu.Menu;
import net.renan.ironganancioso.menu.MenuPage;
import net.renan.ironganancioso.menu.MenuView.Suggest;

public final class BlocksPage {
    public static final MenuPage PAGE = new MenuPage("blocos", "Containers", "minecraft:chest",
            "Impeça que jogadores abram baús e outros containers", BlocksPage::build);

    private static final double REACH = 6.0;

    private BlocksPage() {
    }

    private static void build(Menu menu, ServerPlayer admin) {
        RuleData rules = BlockEntityOpeningBlocker.rules(admin.server);
        menu.section("Geral", "");
        menu.help("Bloqueio de containers: impede abrir baús, máquinas e outros armazenamentos, inclusive em carrinhos, barcos e animais.",
                "Proteger contra quebra: só funciona com o bloqueio ligado e respeita as mesmas listas.");
        menu.toggle("Bloqueio de containers", "Impede abrir baús, máquinas e outros armazenamentos.",
                rules.isEnabled(), rules::setEnabled);
        RuleData protection = BlockEntityOpeningBlocker.protection(admin.server);
        menu.toggle("Proteger contra quebra", "Quem está bloqueado também não quebra containers, e explosões não os destroem.",
                protection.isEnabled(), protection::setEnabled);
        menu.list("blocks", "Liberados", "Blocos e entidades que continuam abrindo normalmente.", rules.exceptions(),
                Suggest.BLOCK, BlockEntityOpeningBlocker.blockableIds(admin.server),
                id -> ForgeRegistries.BLOCKS.containsKey(id) || ForgeRegistries.ENTITY_TYPES.containsKey(id),
                "Adicionar o que estou olhando", () -> lookedAt(admin));
        menu.scope(rules.scope(), admin);
        menu.bypass("blocos", admin);
    }

    private static ResourceLocation lookedAt(ServerPlayer admin) {
        if (admin.pick(REACH, 1.0F, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK)
            return ForgeRegistries.BLOCKS.getKey(admin.level().getBlockState(hit.getBlockPos()).getBlock());
        throw new IllegalArgumentException("Olhe para um bloco antes de abrir o menu.");
    }
}
