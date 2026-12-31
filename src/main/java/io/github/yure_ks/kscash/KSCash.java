package io.github.yure_ks.kscash;

import com.mojang.logging.LogUtils;
import io.github.yure_ks.kscash.conteudo.KSCashAbas;
import io.github.yure_ks.kscash.conteudo.KSCashBlocos;
import io.github.yure_ks.kscash.conteudo.KSCashItens;
import io.github.yure_ks.kscash.rede.RedeKSCash;
import io.github.yure_ks.kscash.servidor.EventosServidor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Ponto de entrada do mod. Roda no cliente e no servidor dedicado,
 * por isso não pode usar nenhuma classe que só existe no cliente.
 */
@Mod(KSCash.MOD_ID)
public final class KSCash {
    public static final String MOD_ID = "kscash";

    private static final Logger LOGGER = LogUtils.getLogger();

    public KSCash(FMLJavaModLoadingContext contexto) {
        IEventBus barramento = contexto.getModEventBus();
        KSCashBlocos.registrar(barramento);
        KSCashItens.registrar(barramento);
        KSCashAbas.registrar(barramento);
        RedeKSCash.registrar();
        MinecraftForge.EVENT_BUS.register(new EventosServidor());
        LOGGER.info("KScash carregado");
    }
}
