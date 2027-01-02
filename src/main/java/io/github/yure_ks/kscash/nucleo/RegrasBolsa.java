package io.github.yure_ks.kscash.nucleo;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * O que o administrador pode mudar na bolsa.
 *
 * @param corretagem           taxa de cada compra ou venda, em centésimos de 1% (100 = 1%)
 * @param segundosDeAtualizacao de quanto em quanto tempo de jogo os preços mudam
 */
public record RegrasBolsa(int corretagem, int segundosDeAtualizacao, List<Empresa> empresas) {
    public static final int MAXIMO_DE_EMPRESAS = 16;

    public RegrasBolsa {
        empresas = List.copyOf(empresas);
        Set<String> ids = new HashSet<>();
        if (corretagem < 0 || corretagem > 1_000 || segundosDeAtualizacao < 10
                || segundosDeAtualizacao > 3_600 || empresas.isEmpty()
                || empresas.size() > MAXIMO_DE_EMPRESAS
                || !empresas.stream().allMatch(e -> e.valida() && ids.add(e.id()))) {
            throw new IllegalArgumentException("Configuração da bolsa inválida");
        }
    }

    public static RegrasBolsa padrao() {
        return new RegrasBolsa(100, 60, List.of(
                new Empresa("RFND", "Rocha Funda", "Mineração", Oscilacao.MEDIA, 4_000),
                new Empresa("TRGD", "Trigo Dourado", "Agricultura", Oscilacao.BAIXA, 1_500),
                new Empresa("CVLH", "Carvalho Velho", "Madeira", Oscilacao.BAIXA, 2_000),
                new Empresa("PDVV", "Pedra Viva", "Construção", Oscilacao.MEDIA, 3_000),
                new Empresa("TRZL", "Trilho Azul", "Transporte", Oscilacao.MEDIA, 2_500),
                new Empresa("FSRS", "Faísca Redstone", "Tecnologia", Oscilacao.ALTA, 6_000),
                new Empresa("MRLT", "Maré Alta", "Pesca", Oscilacao.MEDIA, 1_800),
                new Empresa("FRLN", "Frasco Lunar", "Poções", Oscilacao.ALTA, 8_000)));
    }
}
