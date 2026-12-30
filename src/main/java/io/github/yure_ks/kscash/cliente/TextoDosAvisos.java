package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import net.minecraft.network.chat.Component;

/** Transforma um aviso no texto do idioma do jogador. */
final class TextoDosAvisos {
    static Component texto(CaixaDeAvisos.Aviso aviso) {
        boolean comMensagem = (aviso.tipo().equals("recebeu") || aviso.tipo().equals("enviou"))
                && TextosDoBanco.temMensagem(aviso.motivo());
        return Component.translatable(
                "kscash.aviso." + aviso.tipo() + (comMensagem ? "_msg" : ""),
                Dinheiro.formatar(aviso.valor()), aviso.outro(), aviso.motivo(), aviso.valor());
    }

    static Component app(CaixaDeAvisos.Aviso aviso) {
        return aviso.tipo().equals("pendentes")
                ? Component.literal("Ks phone")
                : Component.translatable("kscash.app.ksbank");
    }

    private TextoDosAvisos() {
    }
}
