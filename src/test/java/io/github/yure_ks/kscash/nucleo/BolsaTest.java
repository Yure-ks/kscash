package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.api.Resultado;
import org.junit.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BolsaTest {
    private long tick;
    private int pedidos;
    private final IdConta ana = IdConta.jogador(new UUID(1, 1));
    private final IdConta bia = IdConta.jogador(new UUID(1, 2));

    private Economia nova(RegrasBolsa regras) {
        Economia economia = new Economia(RegrasEconomia.padrao().comSaldoInicial(1_000_000),
                () -> tick, Vigia.NENHUM, regras, new Random(42));
        economia.registrarJogador(ana, "Ana");
        economia.registrarJogador(bia, "Bia");
        return economia;
    }

    private Economia nova() {
        return nova(RegrasBolsa.padrao());
    }

    private Pedido pedido() {
        return new Pedido("kscash", "b" + pedidos++);
    }

    private static Mercado.Cotacao cotacao(Economia e, IdConta conta, String id) {
        return e.painelDaBolsa(conta).cotacoes().stream()
                .filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    private static long saldo(Economia e, IdConta conta) {
        return e.saldo(conta).orElseThrow();
    }

    private static long circulacao(Economia e) {
        return e.indicadoresDeHoje().emCirculacao();
    }

    private static long custoDe(Economia e, IdConta conta, String id, int quantidade) {
        Mercado.Cotacao c = cotacao(e, conta, id);
        return Mercado.custo(c.base(), c.emitidas(), quantidade);
    }

    private static void conferir(Economia e) {
        assertTrue(e.conferir());
        Economia.conferirEstado(e.exportar());
    }

    @Test
    public void compraMoveDinheiroParaOInvestimento() {
        Economia e = nova();
        long antes = circulacao(e);
        long custo = custoDe(e, ana, "RFND", 10);
        long taxa = Mercado.taxa(custo, 100);

        assertTrue(e.comprarAcoes(pedido(), ana, "RFND", 10, custo + taxa).sucesso());

        assertEquals(1_000_000 - custo - taxa, saldo(e, ana));
        assertEquals(10, cotacao(e, ana, "RFND").posicao().quantidade());
        assertEquals(custo, cotacao(e, ana, "RFND").posicao().custo());
        assertEquals(0, cotacao(e, bia, "RFND").posicao().quantidade());
        // Só a corretagem saiu de circulação: o investido continua contando.
        assertEquals(antes - taxa, circulacao(e));
        conferir(e);
    }

    @Test
    public void comprarEVenderNaHoraSoPerdeAsDuasTaxas() {
        Economia e = nova();
        long custo = custoDe(e, ana, "FRLN", 50);
        long taxa = Mercado.taxa(custo, 100);
        assertTrue(e.comprarAcoes(pedido(), ana, "FRLN", 50, Long.MAX_VALUE).sucesso());
        assertTrue(e.venderAcoes(pedido(), ana, "FRLN", 50, 0).sucesso());

        assertEquals(1_000_000 - 2 * taxa, saldo(e, ana));
        assertEquals(0, cotacao(e, ana, "FRLN").emitidas());
        assertEquals(-2 * taxa, e.painelDaBolsa(ana).negocios().get(0).lucro());
        conferir(e);
    }

    @Test
    public void dividirAOrdemNaoMudaOTotal() {
        assertEquals(Mercado.custo(37.31, 0, 1_000),
                Mercado.custo(37.31, 0, 300) + Mercado.custo(37.31, 300, 700));
        Economia inteira = nova();
        inteira.comprarAcoes(pedido(), ana, "TRGD", 20, Long.MAX_VALUE);
        Economia partida = nova();
        for (int i = 0; i < 4; i++) {
            partida.comprarAcoes(pedido(), ana, "TRGD", 5, Long.MAX_VALUE);
        }
        assertEquals(cotacao(inteira, ana, "TRGD").posicao().custo(),
                cotacao(partida, ana, "TRGD").posicao().custo());
        assertTrue(saldo(partida, ana) <= saldo(inteira, ana));
    }

    @Test
    public void lucroEDinheiroNovoEPrejuizoSaiDeCirculacao() {
        Economia e = nova();
        assertTrue(e.comprarAcoes(pedido(), ana, "PDVV", 100, Long.MAX_VALUE).sucesso());
        long investido = cotacao(e, ana, "PDVV").posicao().custo();
        for (int i = 0; i < 3; i++) {
            assertTrue(e.noticiaNoMercado("PDVV", true));
        }
        long antes = circulacao(e);
        Mercado.Cotacao c = cotacao(e, ana, "PDVV");
        long valor = Mercado.custo(c.base(), c.emitidas() - 100, 100);
        assertTrue(valor > investido);

        assertTrue(e.venderAcoes(pedido(), ana, "PDVV", 100, 0).sucesso());

        assertEquals(antes + valor - investido - Mercado.taxa(valor, 100), circulacao(e));
        conferir(e);

        assertTrue(e.comprarAcoes(pedido(), ana, "PDVV", 100, Long.MAX_VALUE).sucesso());
        for (int i = 0; i < 3; i++) {
            e.noticiaNoMercado("PDVV", false);
        }
        long saldoAntes = saldo(e, ana);
        assertTrue(e.venderAcoes(pedido(), ana, "PDVV", 100, 0).sucesso());
        assertTrue(e.painelDaBolsa(ana).negocios().get(0).lucro() < 0);
        assertTrue(saldo(e, ana) > saldoAntes);
        conferir(e);
    }

    @Test
    public void vendaEmPartesZeraOInvestimento() {
        Economia e = nova();
        e.comprarAcoes(pedido(), ana, "MRLT", 7, Long.MAX_VALUE);
        e.noticiaNoMercado("MRLT", true);
        for (int quantidade : new int[]{3, 3, 1}) {
            assertTrue(e.venderAcoes(pedido(), ana, "MRLT", quantidade, 0).sucesso());
            conferir(e);
        }
        assertEquals(0, cotacao(e, ana, "MRLT").posicao().quantidade());
        assertEquals(0, e.exportar().contas().stream()
                .filter(c -> c.id().equals(IdConta.INVESTIMENTOS)).findFirst().orElseThrow()
                .saldo());
    }

    @Test
    public void recusas() {
        Economia e = nova();
        assertEquals(Resultado.VALOR_INVALIDO,
                e.comprarAcoes(pedido(), ana, "RFND", 0, Long.MAX_VALUE).resultado());
        assertEquals(Resultado.VALOR_INVALIDO,
                e.comprarAcoes(pedido(), ana, "RFND", 1_001, Long.MAX_VALUE).resultado());
        assertEquals(Resultado.BOLSA_FECHADA,
                e.comprarAcoes(pedido(), ana, "NADA", 1, Long.MAX_VALUE).resultado());
        assertEquals(Resultado.PRECO_MUDOU,
                e.comprarAcoes(pedido(), ana, "RFND", 1, 1).resultado());
        assertEquals(Resultado.SALDO_INSUFICIENTE,
                e.comprarAcoes(pedido(), ana, "FRLN", 1_000, Long.MAX_VALUE).resultado());
        assertEquals(Resultado.SEM_ACOES,
                e.venderAcoes(pedido(), ana, "RFND", 1, 0).resultado());
        assertTrue(e.comprarAcoes(pedido(), ana, "RFND", 2, Long.MAX_VALUE).sucesso());
        assertEquals(Resultado.SEM_ACOES,
                e.venderAcoes(pedido(), ana, "RFND", 3, 0).resultado());
        // Ações de outra pessoa não podem ser vendidas.
        assertEquals(Resultado.SEM_ACOES,
                e.venderAcoes(pedido(), bia, "RFND", 1, 0).resultado());
        assertEquals(Resultado.PRECO_MUDOU,
                e.venderAcoes(pedido(), ana, "RFND", 1, Long.MAX_VALUE).resultado());
        assertEquals(Resultado.PEDIDO_INVALIDO, e.comprarAcoes(pedido(),
                IdConta.EMISSAO, "RFND", 1, Long.MAX_VALUE).resultado());
        conferir(e);
    }

    @Test
    public void pedidoRepetidoNaoCompraDuasVezes() {
        Economia e = nova();
        Pedido compra = pedido();
        Resposta primeira = e.comprarAcoes(compra, ana, "CVLH", 5, 100_000);
        long depois = saldo(e, ana);
        assertEquals(primeira, e.comprarAcoes(compra, ana, "CVLH", 5, 100_000));
        assertEquals(depois, saldo(e, ana));
        assertEquals(5, cotacao(e, ana, "CVLH").posicao().quantidade());
        assertEquals(Resultado.PEDIDO_CONFLITANTE,
                e.comprarAcoes(compra, ana, "CVLH", 6, 100_000).resultado());

        Pedido venda = pedido();
        Resposta vendeu = e.venderAcoes(venda, ana, "CVLH", 5, 0);
        assertTrue(vendeu.sucesso());
        long comDinheiro = saldo(e, ana);
        assertEquals(vendeu, e.venderAcoes(venda, ana, "CVLH", 5, 0));
        assertEquals(comDinheiro, saldo(e, ana));
    }

    @Test
    public void bolsaPausadaNaoNegociaNemMudaPreco() {
        Economia e = nova();
        e.comprarAcoes(pedido(), ana, "TRZL", 3, Long.MAX_VALUE);
        assertTrue(e.pausarMercado(true));
        assertFalse(e.pausarMercado(true));
        long preco = cotacao(e, ana, "TRZL").preco();
        e.atualizarMercado();
        assertEquals(preco, cotacao(e, ana, "TRZL").preco());
        assertEquals(Resultado.BOLSA_FECHADA,
                e.comprarAcoes(pedido(), ana, "TRZL", 1, Long.MAX_VALUE).resultado());
        assertEquals(Resultado.BOLSA_FECHADA,
                e.venderAcoes(pedido(), ana, "TRZL", 1, 0).resultado());
        assertTrue(e.pausarMercado(false));
        assertTrue(e.venderAcoes(pedido(), ana, "TRZL", 1, 0).sucesso());
    }

    @Test
    public void milharesDeNegociosNaoCriamNemSomemDinheiroSemRegistro() {
        Economia e = nova();
        Random sorte = new Random(5);
        List<String> ids = RegrasBolsa.padrao().empresas().stream().map(Empresa::id).toList();
        for (int i = 0; i < 20_000; i++) {
            IdConta conta = sorte.nextBoolean() ? ana : bia;
            String id = ids.get(sorte.nextInt(ids.size()));
            int quantidade = 1 + sorte.nextInt(30);
            switch (sorte.nextInt(5)) {
                case 0, 1 -> e.comprarAcoes(pedido(), conta, id, quantidade, Long.MAX_VALUE);
                case 2, 3 -> {
                    int tem = cotacao(e, conta, id).posicao().quantidade();
                    if (tem > 0) {
                        assertTrue(e.venderAcoes(pedido(), conta, id,
                                1 + sorte.nextInt(Math.min(tem, 1_000)), 0).sucesso());
                    }
                }
                default -> {
                    tick += 1_200;
                    e.atualizarMercado();
                }
            }
            if (i % 2_000 == 0) {
                conferir(e);
            }
        }
        conferir(e);
        assertTrue(saldo(e, ana) >= 0 && saldo(e, bia) >= 0);
    }

    @Test
    public void precosFicamEntreOPisoEOTeto() {
        Economia e = nova();
        for (int i = 0; i < 50_000; i++) {
            e.atualizarMercado();
            if (i % 500 == 0) {
                for (Empresa empresa : RegrasBolsa.padrao().empresas()) {
                    long preco = cotacao(e, ana, empresa.id()).preco();
                    assertTrue(preco >= empresa.precoInicial() / 5 - 1);
                    assertTrue(preco <= empresa.precoInicial() * 5 + 1);
                }
            }
        }
        for (int i = 0; i < 200; i++) {
            e.noticiaNoMercado("RFND", false);
        }
        assertEquals(800, cotacao(e, ana, "RFND").preco());
        assertEquals(Mercado.PONTOS_DO_HISTORICO,
                cotacao(e, ana, "RFND").historico().size());
        assertEquals(Mercado.NOTICIAS, e.painelDaBolsa(ana).noticias().size());
    }

    @Test
    public void carteiraEPrecosVoltamComOsDadosGravados() {
        Economia e = nova();
        e.comprarAcoes(pedido(), ana, "RFND", 4, Long.MAX_VALUE);
        e.comprarAcoes(pedido(), bia, "FSRS", 2, Long.MAX_VALUE);
        e.atualizarMercado();
        e.noticiaNoMercado("FSRS", true);
        e.pausarMercado(true);

        Economia outra = nova();
        outra.restaurar(e.exportar());

        assertEquals(e.painelDaBolsa(ana), outra.painelDaBolsa(ana));
        assertEquals(e.painelDaBolsa(bia), outra.painelDaBolsa(bia));
        assertTrue(outra.mercadoPausado());
        conferir(outra);
    }

    @Test
    public void empresaRetiradaDaConfiguracaoSoPodeSerVendida() {
        Economia e = nova();
        e.comprarAcoes(pedido(), ana, "RFND", 4, Long.MAX_VALUE);
        RegrasBolsa so = new RegrasBolsa(100, 60, List.of(new Empresa("NOVA", "Nova",
                "Testes", Oscilacao.BAIXA, 1_000)));
        Economia outra = nova(so);
        outra.restaurar(e.exportar());

        assertEquals(2, outra.painelDaBolsa(ana).cotacoes().size());
        assertEquals(1, outra.painelDaBolsa(bia).cotacoes().size());
        assertFalse(cotacao(outra, ana, "RFND").negociavel());
        assertEquals(Resultado.BOLSA_FECHADA,
                outra.comprarAcoes(pedido(), ana, "RFND", 1, Long.MAX_VALUE).resultado());
        assertTrue(outra.venderAcoes(pedido(), ana, "RFND", 4, 0).sucesso());
        conferir(outra);
    }

    @Test
    public void migracaoLevaAsAcoes() {
        Economia e = nova();
        IdConta nova = IdConta.jogador(new UUID(1, 3));
        e.comprarAcoes(pedido(), ana, "RFND", 4, Long.MAX_VALUE);
        e.registrarJogador(nova, "Ana2");
        e.comprarAcoes(pedido(), nova, "RFND", 1, Long.MAX_VALUE);

        assertTrue(e.migrar(ana, nova, "admin").sucesso());

        assertEquals(5, cotacao(e, nova, "RFND").posicao().quantidade());
        assertEquals(2, e.painelDaBolsa(nova).negocios().size());
        assertTrue(e.venderAcoes(pedido(), nova, "RFND", 5, 0).sucesso());
        conferir(e);
    }

    @Test
    public void carteiraAdulteradaNaoPassa() {
        Economia e = nova();
        e.comprarAcoes(pedido(), ana, "RFND", 4, Long.MAX_VALUE);
        Estado estado = e.exportar();
        Estado.Bolsa bolsa = estado.bolsa();
        Estado.Acoes a = bolsa.acoes().get(0);
        Estado adulterado = new Estado(estado.contas(), estado.transacoes(), estado.pedidos(),
                estado.cobrancas(), estado.estornado(), estado.creditado(), estado.dias(),
                estado.proximoNumero(), estado.series(), estado.saques(),
                new Estado.Bolsa(false, bolsa.titulos(), List.of(new Estado.Acoes(a.conta(),
                        a.empresa(), a.quantidade(), a.custo() + 1, a.taxas())),
                        bolsa.negocios(), bolsa.noticias()));
        try {
            Economia.conferirEstado(adulterado);
            throw new AssertionError("deveria recusar");
        } catch (IllegalArgumentException esperado) {
            assertTrue(esperado.getMessage().contains("investido"));
        }
    }
}
