package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.nucleo.Cedulas;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;

/** Como os valores e os movimentos aparecem nas telas. */
final class TextosDoBanco {
    static final int ENTRADA = 0xFF5DCAA5;
    static final int SAIDA = 0xFFF09595;
    /** Motivos que o próprio KScash grava e que não são uma mensagem de alguém. */
    private static final Set<String> SEM_MENSAGEM =
            Set.of("Transferência", "Saldo inicial", "Ajuste do administrador",
                    "Migração de conta", "Saque no caixa eletrônico",
                    "Depósito no caixa eletrônico");

    static boolean temMensagem(String motivo) {
        return !motivo.isBlank() && !SEM_MENSAGEM.contains(motivo);
    }

    static Component dinheiro(long centavos) {
        return Component.literal(Dinheiro.formatar(centavos));
    }

    /** Com sinal: +K$ 10,00 ou -K$ 10,00. */
    static String comSinal(long centavos) {
        return (centavos > 0 ? "+" : "") + Dinheiro.formatar(centavos);
    }

    static int cor(long centavos) {
        return centavos < 0 ? SAIDA : ENTRADA;
    }

    /** Ex.: "1 × K$ 50, 3 × K$ 20". As quantidades seguem {@link Cedulas#VALORES}. */
    static String notas(int[] quantidades) {
        StringJoiner texto = new StringJoiner(", ");
        for (int i = 0; i < quantidades.length; i++) {
            if (quantidades[i] > 0) {
                texto.add(quantidades[i] + " × " + Dinheiro.SIMBOLO + " "
                        + Cedulas.VALORES.get(i));
            }
        }
        return texto.toString();
    }

    static Component dia(long tick) {
        return Component.translatable("kscash.tela.dia", tick / 24_000);
    }

    static Component tipo(ContaDoBanco.Linha linha) {
        String chave = "kscash.mov." + linha.tipo().name().toLowerCase(Locale.ROOT);
        if (linha.tipo() == TipoMovimento.TRANSFERENCIA
                || linha.tipo() == TipoMovimento.COBRANCA
                || linha.tipo() == TipoMovimento.ESTORNO) {
            chave += linha.valor() < 0 ? ".saida" : ".entrada";
        }
        return Component.translatable(chave);
    }

    /** A linha principal no extrato: com quem foi, ou o que foi. */
    static Component resumo(ContaDoBanco.Linha linha) {
        if (linha.tipo() == TipoMovimento.TRANSFERENCIA && !linha.outro().isEmpty()) {
            return Component.translatable(
                    linha.valor() < 0 ? "kscash.banco.para" : "kscash.banco.de", linha.outro());
        }
        return temMensagem(linha.motivo()) ? Component.literal(linha.motivo()) : tipo(linha);
    }

    private TextosDoBanco() {
    }
}
