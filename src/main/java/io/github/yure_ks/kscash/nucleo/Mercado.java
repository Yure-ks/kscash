package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.IdConta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Os preços e as carteiras da KS Bolsa. Não mexe em saldo nenhum: quem move o dinheiro é
 * a {@link Economia}, que guarda este objeto e só o usa sob o próprio bloqueio.
 *
 * <p>Cada ação em mãos dos jogadores encarece a próxima um pouco (a curva). Comprar sobe
 * por ela e vender desce pela mesma, ação por ação, então comprar e vender em seguida
 * devolve exatamente o mesmo valor, e dividir uma ordem não muda o total.</p>
 */
public final class Mercado {
    /** Com esta quantidade de ações em mãos, o preço fica o dobro. */
    public static final int LIQUIDEZ = 10_000;
    public static final int MAXIMO_POR_ORDEM = 1_000;
    public static final int MAXIMO_EMITIDAS = 100_000;
    public static final int PONTOS_DO_HISTORICO = 240;
    public static final int NEGOCIOS_POR_CONTA = 50;
    public static final int NOTICIAS = 10;
    public static final int MODELOS_DE_NOTICIA = 4;

    /** Força que puxa o preço de volta ao valor justo, e o valor justo ao preço inicial. */
    private static final double ATRACAO = 0.02;
    private static final double ATRACAO_DO_JUSTO = 0.005;
    private static final double CHANCE_DE_NOTICIA = 1.0 / 30;
    /** O preço fica entre um quinto e cinco vezes o inicial: nenhuma empresa quebra. */
    private static final double PISO = 0.2;
    private static final double TETO = 5;

    /** Um negócio feito por uma conta. {@code lucro} só vale para vendas, já com as taxas. */
    public record Negocio(long tick, String empresa, boolean compra, int quantidade, long valor,
                          long taxa, long lucro) {
    }

    public record Noticia(long tick, String empresa, boolean alta, int modelo) {
    }

    /** As ações de uma empresa em uma conta. {@code custo} é o que está investido. */
    public record Posicao(int quantidade, long custo, long taxas) {
        static final Posicao NENHUMA = new Posicao(0, 0, 0);
    }

    /**
     * Uma empresa como a tela a mostra.
     *
     * @param preco    da próxima ação, em centavos
     * @param variacao em um dia de Minecraft, em centésimos de 1%
     */
    public record Cotacao(String id, String nome, String setor, Oscilacao oscilacao,
                          boolean negociavel, double base, int emitidas, long preco,
                          int variacao, Posicao posicao, List<Long> historico) {
    }

    /**
     * Tudo o que a tela da bolsa precisa, para uma conta.
     *
     * @param segundos de quanto em quanto tempo o histórico ganha um ponto
     */
    public record Painel(boolean pausada, int corretagem, int segundos, List<Cotacao> cotacoes,
                         List<Negocio> negocios, List<Noticia> noticias) {
    }

    /** Um dia de Minecraft dura 20 minutos. */
    public static int pontosPorDia(int segundos) {
        return Math.max(1, 1_200 / segundos);
    }

    private static final class Titulo {
        private Empresa empresa;
        private double base;
        private double justo;
        /** Fora da configuração: quem tem ainda pode vender, ninguém compra. */
        private boolean negociavel = true;
        private int emitidas;
        private final List<Long> historico = new ArrayList<>();
    }

    private final RegrasBolsa regras;
    private final RandomGenerator acaso;
    private final Map<String, Titulo> titulos = new LinkedHashMap<>();
    private final Map<IdConta, Map<String, Posicao>> carteiras = new LinkedHashMap<>();
    private final Map<IdConta, List<Negocio>> negocios = new LinkedHashMap<>();
    private final List<Noticia> noticias = new ArrayList<>();
    private boolean pausada;

    Mercado(RegrasBolsa regras, RandomGenerator acaso) {
        this.regras = regras;
        this.acaso = acaso;
        regras.empresas().forEach(this::estrear);
    }

    // ----- Contas da curva (o cliente usa as mesmas para mostrar o total) -----

    /** O preço, em centavos, da ação que vem depois de {@code emitidas}. */
    public static long precoDaAcao(double base, int emitidas) {
        return Math.max(1, Math.round(base * 100 * (1 + emitidas / (double) LIQUIDEZ)));
    }

    /** Quanto custam as próximas {@code quantidade} ações, sem a corretagem. */
    public static long custo(double base, int emitidas, int quantidade) {
        long total = 0;
        for (int i = 0; i < quantidade; i++) {
            total += precoDaAcao(base, emitidas + i);
        }
        return total;
    }

    /** Arredondada para cima: dividir uma ordem nunca paga menos taxa. */
    public static long taxa(long valor, int corretagem) {
        return (valor * corretagem + 9_999) / 10_000;
    }

    // ----- Preços -----

    private void estrear(Empresa empresa) {
        Titulo titulo = new Titulo();
        titulo.empresa = empresa;
        titulo.base = titulo.justo = empresa.precoInicial() / 100.0;
        // Um passado curto, para o gráfico não começar vazio.
        for (int i = 0; i < PONTOS_DO_HISTORICO; i++) {
            mover(titulo);
            anotarPreco(titulo);
        }
        titulos.put(empresa.id(), titulo);
    }

    private void mover(Titulo titulo) {
        double inicial = Math.log(titulo.empresa.precoInicial() / 100.0);
        double passo = titulo.empresa.oscilacao().passo;
        double justo = Math.log(titulo.justo);
        justo += ATRACAO_DO_JUSTO * (inicial - justo) + passo / 2 * acaso.nextGaussian();
        justo = limitar(justo, inicial);
        double base = Math.log(titulo.base);
        base += ATRACAO * (justo - base) + passo * acaso.nextGaussian();
        titulo.justo = Math.exp(justo);
        titulo.base = Math.exp(limitar(base, inicial));
    }

    private static double limitar(double valor, double inicial) {
        return Math.max(inicial + Math.log(PISO), Math.min(inicial + Math.log(TETO), valor));
    }

    private static void anotarPreco(Titulo titulo) {
        titulo.historico.add(precoDaAcao(titulo.base, titulo.emitidas));
        while (titulo.historico.size() > PONTOS_DO_HISTORICO) {
            titulo.historico.remove(0);
        }
    }

    /** Um passo do mercado. Devolve a notícia que saiu, ou null. */
    Noticia atualizar(long tick) {
        if (pausada) {
            return null;
        }
        List<Titulo> abertos = titulos.values().stream().filter(t -> t.negociavel).toList();
        abertos.forEach(this::mover);
        Noticia noticia = null;
        if (acaso.nextDouble() < CHANCE_DE_NOTICIA && !abertos.isEmpty()) {
            Titulo sorteado = abertos.get(acaso.nextInt(abertos.size()));
            noticia = aplicar(sorteado, acaso.nextBoolean(), tick);
        }
        abertos.forEach(Mercado::anotarPreco);
        return noticia;
    }

    /** O preço salta de uma vez, e o valor justo junto: não há volta garantida para explorar. */
    private Noticia aplicar(Titulo titulo, boolean alta, long tick) {
        double salto = (0.04 + 0.06 * acaso.nextDouble()) * titulo.empresa.oscilacao().pesoDaNoticia;
        double fator = Math.exp(alta ? salto : -salto);
        double inicial = Math.log(titulo.empresa.precoInicial() / 100.0);
        titulo.base = Math.exp(limitar(Math.log(titulo.base * fator), inicial));
        titulo.justo = Math.exp(limitar(Math.log(titulo.justo * fator), inicial));
        Noticia noticia = new Noticia(tick, titulo.empresa.id(), alta,
                acaso.nextInt(MODELOS_DE_NOTICIA));
        noticias.add(0, noticia);
        while (noticias.size() > NOTICIAS) {
            noticias.remove(noticias.size() - 1);
        }
        return noticia;
    }

    /** Notícia criada por um administrador. Null se a empresa não existe. */
    Noticia noticiar(String empresa, boolean alta, long tick) {
        Titulo titulo = titulos.get(empresa);
        if (titulo == null || !titulo.negociavel) {
            return null;
        }
        Noticia noticia = aplicar(titulo, alta, tick);
        anotarPreco(titulo);
        return noticia;
    }

    boolean pausada() {
        return pausada;
    }

    void pausar(boolean pausar) {
        pausada = pausar;
    }

    // ----- Carteiras -----

    boolean existe(String empresa) {
        return titulos.containsKey(empresa);
    }

    boolean negociavel(String empresa) {
        Titulo titulo = titulos.get(empresa);
        return titulo != null && titulo.negociavel;
    }

    int corretagem() {
        return regras.corretagem();
    }

    int emitidas(String empresa) {
        return titulos.get(empresa).emitidas;
    }

    long custoDeCompra(String empresa, int quantidade) {
        Titulo titulo = titulos.get(empresa);
        return custo(titulo.base, titulo.emitidas, quantidade);
    }

    /** Pela mesma curva da compra, de trás para a frente. */
    long valorDeVenda(String empresa, int quantidade) {
        Titulo titulo = titulos.get(empresa);
        return custo(titulo.base, titulo.emitidas - quantidade, quantidade);
    }

    Posicao posicao(IdConta conta, String empresa) {
        return carteiras.getOrDefault(conta, Map.of()).getOrDefault(empresa, Posicao.NENHUMA);
    }

    /** A parte do que foi investido (e das taxas) que corresponde a estas ações. */
    Posicao parte(IdConta conta, String empresa, int quantidade) {
        Posicao tem = posicao(conta, empresa);
        if (quantidade == tem.quantidade()) {
            return tem;
        }
        return new Posicao(quantidade, proporcao(tem.custo(), quantidade, tem.quantidade()),
                proporcao(tem.taxas(), quantidade, tem.quantidade()));
    }

    private static long proporcao(long total, int parte, int todo) {
        return java.math.BigInteger.valueOf(total).multiply(java.math.BigInteger.valueOf(parte))
                .divide(java.math.BigInteger.valueOf(todo)).longValueExact();
    }

    void comprar(IdConta conta, String empresa, int quantidade, long custo, long taxa,
                 long tick) {
        Posicao tem = posicao(conta, empresa);
        carteiras.computeIfAbsent(conta, c -> new LinkedHashMap<>()).put(empresa,
                new Posicao(tem.quantidade() + quantidade, tem.custo() + custo,
                        tem.taxas() + taxa));
        titulos.get(empresa).emitidas += quantidade;
        anotar(conta, new Negocio(tick, empresa, true, quantidade, custo, taxa, 0));
    }

    void vender(IdConta conta, String empresa, Posicao parte, long valor, long taxa, long tick) {
        Posicao tem = posicao(conta, empresa);
        int sobram = tem.quantidade() - parte.quantidade();
        Map<String, Posicao> carteira = carteiras.get(conta);
        if (sobram == 0) {
            carteira.remove(empresa);
            if (carteira.isEmpty()) {
                carteiras.remove(conta);
            }
        } else {
            carteira.put(empresa, new Posicao(sobram, tem.custo() - parte.custo(),
                    tem.taxas() - parte.taxas()));
        }
        titulos.get(empresa).emitidas -= parte.quantidade();
        anotar(conta, new Negocio(tick, empresa, false, parte.quantidade(), valor, taxa,
                valor - taxa - parte.custo() - parte.taxas()));
    }

    private void anotar(IdConta conta, Negocio negocio) {
        List<Negocio> feitos = negocios.computeIfAbsent(conta, c -> new ArrayList<>());
        feitos.add(0, negocio);
        while (feitos.size() > NEGOCIOS_POR_CONTA) {
            feitos.remove(feitos.size() - 1);
        }
    }

    /** Soma do que está investido; tem de ser igual ao saldo da conta de investimentos. */
    long investido() {
        long total = 0;
        for (Map<String, Posicao> carteira : carteiras.values()) {
            for (Posicao posicao : carteira.values()) {
                total = Math.addExact(total, posicao.custo());
            }
        }
        return total;
    }

    /** As ações e o histórico passam para a conta nova. */
    void migrar(IdConta antiga, IdConta nova) {
        Map<String, Posicao> velha = carteiras.remove(antiga);
        if (velha != null) {
            Map<String, Posicao> destino =
                    carteiras.computeIfAbsent(nova, c -> new LinkedHashMap<>());
            velha.forEach((empresa, p) -> destino.merge(empresa, p, (a, b) -> new Posicao(
                    a.quantidade() + b.quantidade(), a.custo() + b.custo(),
                    a.taxas() + b.taxas())));
        }
        List<Negocio> antigos = negocios.remove(antiga);
        if (antigos != null) {
            antigos.addAll(negocios.getOrDefault(nova, List.of()));
            antigos.sort((a, b) -> Long.compare(b.tick(), a.tick()));
            negocios.put(nova, new ArrayList<>(antigos.subList(0,
                    Math.min(antigos.size(), NEGOCIOS_POR_CONTA))));
        }
    }

    // ----- Consulta -----

    Painel painel(IdConta conta) {
        List<Cotacao> cotacoes = new ArrayList<>();
        titulos.forEach((id, t) -> {
            Posicao posicao = posicao(conta, id);
            if (!t.negociavel && posicao.quantidade() == 0) {
                return;
            }
            long preco = precoDaAcao(t.base, t.emitidas);
            int tamanho = t.historico.size();
            long antes = tamanho == 0 ? preco
                    : t.historico.get(Math.max(0,
                    tamanho - 1 - pontosPorDia(regras.segundosDeAtualizacao())));
            cotacoes.add(new Cotacao(id, t.empresa.nome(), t.empresa.setor(),
                    t.empresa.oscilacao(), t.negociavel, t.base, t.emitidas, preco,
                    (int) Math.round((preco - antes) * 10_000.0 / antes), posicao,
                    List.copyOf(t.historico)));
        });
        return new Painel(pausada, regras.corretagem(), regras.segundosDeAtualizacao(), cotacoes,
                List.copyOf(negocios.getOrDefault(conta, List.of())), List.copyOf(noticias));
    }

    // ----- Gravação -----

    Estado.Bolsa exportar() {
        List<Estado.Titulo> precos = titulos.values().stream()
                .map(t -> new Estado.Titulo(t.empresa, t.base, t.justo, List.copyOf(t.historico)))
                .toList();
        List<Estado.Acoes> acoes = new ArrayList<>();
        carteiras.forEach((conta, carteira) -> carteira.forEach((empresa, p) -> acoes.add(
                new Estado.Acoes(conta, empresa, p.quantidade(), p.custo(), p.taxas()))));
        List<Estado.NegocioFeito> feitos = new ArrayList<>();
        negocios.forEach((conta, lista) -> lista.forEach(
                n -> feitos.add(new Estado.NegocioFeito(conta, n))));
        return new Estado.Bolsa(pausada, precos, acoes, feitos, List.copyOf(noticias));
    }

    /** Os dados já passaram por {@link Economia#conferirEstado}. */
    void restaurar(Estado.Bolsa bolsa) {
        titulos.clear();
        carteiras.clear();
        negocios.clear();
        noticias.clear();
        pausada = bolsa.pausada();
        Map<String, Estado.Titulo> gravados = new LinkedHashMap<>();
        bolsa.titulos().forEach(t -> gravados.put(t.empresa().id(), t));
        for (Empresa empresa : regras.empresas()) {
            Estado.Titulo gravado = gravados.remove(empresa.id());
            if (gravado == null) {
                estrear(empresa);
            } else {
                recolocar(empresa, gravado, true);
            }
        }
        for (Estado.Titulo gravado : gravados.values()) {
            if (bolsa.acoes().stream()
                    .anyMatch(a -> a.empresa().equals(gravado.empresa().id()))) {
                recolocar(gravado.empresa(), gravado, false);
            }
        }
        for (Estado.Acoes a : bolsa.acoes()) {
            carteiras.computeIfAbsent(a.conta(), c -> new LinkedHashMap<>())
                    .put(a.empresa(), new Posicao(a.quantidade(), a.custo(), a.taxas()));
            titulos.get(a.empresa()).emitidas += a.quantidade();
        }
        bolsa.negocios().forEach(n -> negocios
                .computeIfAbsent(n.conta(), c -> new ArrayList<>()).add(n.negocio()));
        noticias.addAll(bolsa.noticias());
    }

    private void recolocar(Empresa empresa, Estado.Titulo gravado, boolean negociavel) {
        Titulo titulo = new Titulo();
        titulo.empresa = empresa;
        titulo.base = gravado.base();
        titulo.justo = gravado.justo();
        titulo.negociavel = negociavel;
        titulo.historico.addAll(gravado.historico());
        titulos.put(empresa.id(), titulo);
    }
}
