package org.julihyrostudio.easypipe.production.neoforge;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import org.julihyrostudio.easypipe.production.neoforge.client.ModKeyMappings;
import net.neoforged.neoforge.common.NeoForge;
import org.julihyrostudio.easypipe.production.api.EasyPipeApi;
import org.julihyrostudio.easypipe.production.api.ModInfo;
import org.julihyrostudio.easypipe.production.mc1211.VanillaContainerAdapter;
import org.julihyrostudio.easypipe.production.neoforge.network.ModNetwork;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModBlockEntities;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModBlocks;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModCreativeTabs;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModDataComponents;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModItems;
import org.julihyrostudio.easypipe.production.neoforge.server.ServerTickHandler;
import org.julihyrostudio.easypipe.production.shared.network.PipeNetworkManager;
import org.julihyrostudio.easypipe.production.shared.policy.EvenSplitPolicy;
import org.slf4j.Logger;

@Mod(ModInfo.MOD_ID)
public final class EasyPipeNeoForge {
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final PipeNetworkManager NETWORK_MANAGER = new PipeNetworkManager();

    public EasyPipeNeoForge(IEventBus modEventBus) {
        LOGGER.info("Initializing {} by {}", ModInfo.MOD_NAME, ModInfo.AUTHOR);

        // Register core vanilla adapter & default distribution policy through External API
        EasyPipeApi.registerContainerAdapter(new VanillaContainerAdapter());
        EasyPipeApi.registerDistributionPolicy(new EvenSplitPolicy());

        ModBlocks.BLOCKS.register(modEventBus);
        ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        modEventBus.addListener(ModNetwork::register);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modEventBus.addListener(ModKeyMappings::register);
        }

        NeoForge.EVENT_BUS.addListener(ServerTickHandler::onServerTick);
        NeoForge.EVENT_BUS.addListener(ServerTickHandler::onServerStopping);
    }
}
