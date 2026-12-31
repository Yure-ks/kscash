package io.github.yure_ks.kscash.nucleo;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** As notas de KS MONEY e como um saque é dividido entre elas. */
public final class Cedulas {
    /** Os valores das notas, em K$ inteiros, do maior para o menor. */
    public static final List<Integer> VALORES = List.of(100, 50, 20, 1);

    /**
     * Notas iguais de uma mesma série.
     *
     * @param serie o saque que deu origem às notas
     * @param valor o valor de cada nota, em K$ inteiros
     */
    public record Maco(UUID serie, int valor, int quantidade) {
    }

    /**
     * Divide um valor inteiro em K$ usando o menor número de notas possível. Começar sempre
     * pela maior não serve: K$ 60 são 3 notas de 20, e não 1 de 50 e 10 de 1.
     *
     * @return quantas notas de cada valor, na ordem de {@link #VALORES}
     */
    public static int[] distribuir(long reais) {
        if (reais < 0 || reais > 100L * Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Valor fora do alcance: " + reais);
        }
        int[] melhor = null;
        long menor = Long.MAX_VALUE;
        // Na melhor divisão há no máximo 1 nota de 50, 4 de 20 e 19 de 1: acima disso,
        // um grupo delas troca por uma nota maior. Basta experimentar essas possibilidades.
        for (int cinquentas = 0; cinquentas <= 1; cinquentas++) {
            for (int vintes = 0; vintes <= 4; vintes++) {
                long resto = reais - 50L * cinquentas - 20L * vintes;
                if (resto < 0) {
                    continue;
                }
                long notas = cinquentas + vintes + resto / 100 + resto % 100;
                if (notas < menor) {
                    menor = notas;
                    melhor = new int[]{(int) (resto / 100), cinquentas, vintes,
                            (int) (resto % 100)};
                }
            }
        }
        return melhor;
    }

    /** As notas de uma série nova. */
    static List<Maco> macos(UUID serie, int[] quantidades) {
        List<Maco> macos = new ArrayList<>();
        for (int i = 0; i < quantidades.length; i++) {
            if (quantidades[i] > 0) {
                macos.add(new Maco(serie, VALORES.get(i), quantidades[i]));
            }
        }
        return macos;
    }

    private Cedulas() {
    }
}
