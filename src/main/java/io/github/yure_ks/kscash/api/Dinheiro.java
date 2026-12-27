package io.github.yure_ks.kscash.api;

import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * KS MONEY. Todo valor do KScash é um número inteiro de centavos:
 * K$ 1,00 = 100. Assim não há erros de arredondamento.
 */
public final class Dinheiro {
    public static final String SIMBOLO = "K$";

    private static final Pattern TEXTO = Pattern.compile("(\\d{1,3}(?:\\.\\d{3})+|\\d+)(?:,(\\d{1,2}))?");

    /** Converte reais de KS MONEY inteiros em centavos. Ex.: deKs(5) = 500. */
    public static long deKs(long ks) {
        return Math.multiplyExact(ks, 100L);
    }

    /** Ex.: 123456 vira "K$ 1.234,56". */
    public static String formatar(long centavos) {
        long absoluto = Math.abs(centavos);
        String inteiro = Long.toString(absoluto / 100);
        StringBuilder texto = new StringBuilder(inteiro);
        for (int i = inteiro.length() - 3; i > 0; i -= 3) {
            texto.insert(i, '.');
        }
        long resto = absoluto % 100;
        texto.append(',').append(resto < 10 ? "0" : "").append(resto);
        return (centavos < 0 ? "-" : "") + SIMBOLO + " " + texto;
    }

    /**
     * Lê um valor digitado, como "50", "1.234,56" ou "K$ 2,5".
     * Devolve vazio se o texto não for um valor válido e não negativo.
     */
    public static OptionalLong ler(String digitado) {
        if (digitado == null) {
            return OptionalLong.empty();
        }
        String limpo = digitado.strip();
        if (limpo.startsWith(SIMBOLO)) {
            limpo = limpo.substring(SIMBOLO.length()).strip();
        }
        Matcher partes = TEXTO.matcher(limpo);
        if (!partes.matches()) {
            return OptionalLong.empty();
        }
        String inteiro = partes.group(1).replace(".", "");
        if (inteiro.length() > 13) {
            return OptionalLong.empty();
        }
        String decimal = partes.group(2) == null ? "" : partes.group(2);
        decimal = (decimal + "00").substring(0, 2);
        return OptionalLong.of(Long.parseLong(inteiro) * 100 + Long.parseLong(decimal));
    }

    private Dinheiro() {
    }
}
