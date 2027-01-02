package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.nucleo.Mercado;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Contas e textos usados pelas telas da KS Bolsa. */
final class TextosDaBolsa {
    static final int ALTA = 0xFF5DCAA5;
    static final int BAIXA = 0xFFF09595;

    /** Quanto entraria vendendo estas ações agora, já sem a corretagem. */
    static long valorDeVenda(Mercado.Cotacao c, int quantidade, int corretagem) {
        long bruto = Mercado.custo(c.base(), c.emitidas() - quantidade, quantidade);
        return bruto - Mercado.taxa(bruto, corretagem);
    }

    /** Quanto sairia comprando agora, já com a corretagem. */
    static long totalDeCompra(Mercado.Cotacao c, int quantidade, int corretagem) {
        long bruto = Mercado.custo(c.base(), c.emitidas(), quantidade);
        return bruto + Mercado.taxa(bruto, corretagem);
    }

    /** Vendendo tudo agora, quanto ganharia ou perderia, contando as duas taxas. */
    static long lucro(Mercado.Cotacao c, int corretagem) {
        Mercado.Posicao p = c.posicao();
        return p.quantidade() == 0 ? 0
                : valorDeVenda(c, p.quantidade(), corretagem) - p.custo() - p.taxas();
    }

    /** Ex.: "▲ 2,3%". A seta acompanha a cor, para quem não distingue verde de vermelho. */
    static String variacao(int porDezMil) {
        String numero = String.format(Locale.ROOT, "%.1f", Math.abs(porDezMil) / 100.0)
                .replace('.', ',');
        return (porDezMil > 0 ? "▲ " : porDezMil < 0 ? "▼ " : "") + numero + "%";
    }

    static int cor(long valor) {
        return valor > 0 ? ALTA : valor < 0 ? BAIXA : Desenho.APAGADO;
    }

    static String comSinal(long centavos) {
        return (centavos > 0 ? "+" : "") + Dinheiro.formatar(centavos);
    }

    static Component risco(Mercado.Cotacao c) {
        return Component.translatable("kscash.bolsa.risco."
                + c.oscilacao().name().toLowerCase(Locale.ROOT));
    }

    static Component acoes(int quantidade) {
        return quantidade == 1 ? Component.translatable("kscash.bolsa.uma_acao")
                : Component.translatable("kscash.bolsa.acoes", quantidade);
    }

    private TextosDaBolsa() {
    }
}
