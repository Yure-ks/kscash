package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Indicadores;
import io.github.yure_ks.kscash.api.Operacao;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.TipoMovimento;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CedulasTest {
    private long tick;
    private boolean cancelar;
    private Economia economia;
    private final IdConta ana = IdConta.jogador(new UUID(1, 1));
    private final IdConta bia = IdConta.jogador(new UUID(1, 2));
    private int proximo;

    @Before
    public void preparar() {
        economia = new Economia(RegrasEconomia.padrao().comSaldoInicial(10_000), () -> tick, new Vigia() {
            @Override
            public boolean permitir(Operacao operacao) {
                return !cancelar;
            }
        });
        economia.abrirConta(ana);
        economia.abrirConta(bia);
    }

    private Pedido pedido() {
        return new Pedido("kscash", "n" + proximo++);
    }

    private long saldo(IdConta conta) {
        return economia.saldo(conta).orElseThrow();
    }

    private static long soma(List<Cedulas.Maco> notas) {
        return notas.stream().mapToLong(m -> 100L * m.valor() * m.quantidade()).sum();
    }

    private static Cedulas.Maco maco(Cedulas.Maco modelo, int quantidade) {
        return new Cedulas.Maco(modelo.serie(), modelo.valor(), quantidade);
    }

    @Test
    public void usaOMenorNumeroDeNotas() {
        assertArrayEquals(new int[]{0, 0, 3, 0}, Cedulas.distribuir(60));
        assertArrayEquals(new int[]{0, 1, 3, 0}, Cedulas.distribuir(110));
        assertArrayEquals(new int[]{50, 0, 0, 0}, Cedulas.distribuir(5_000));
        assertArrayEquals(new int[]{0, 0, 0, 0}, Cedulas.distribuir(0));
        // Compara com a busca completa de todos os valores até o limite diário.
        int[] minimo = new int[6_001];
        for (int v = 1; v < minimo.length; v++) {
            minimo[v] = Integer.MAX_VALUE;
            for (int nota : Cedulas.VALORES) {
                if (nota <= v) {
                    minimo[v] = Math.min(minimo[v], minimo[v - nota] + 1);
                }
            }
            int[] n = Cedulas.distribuir(v);
            assertEquals(v, 100 * n[0] + 50 * n[1] + 20 * n[2] + n[3]);
            assertEquals("K$ " + v, minimo[v], n[0] + n[1] + n[2] + n[3]);
        }
    }

    @Test
    public void saqueViraNotasSemMudarODinheiroQueExiste() {
        Economia.Saque saque = economia.sacar(pedido(), ana, 6_000);
        assertTrue(saque.resposta().sucesso());
        assertEquals(List.of(new Cedulas.Maco(saque.resposta().id(), 20, 3)), saque.notas());
        assertEquals(4_000, saldo(ana));
        assertEquals(20_000, economia.indicadoresDeHoje().emCirculacao());
        assertEquals(TipoMovimento.SAQUE, economia.historico(ana, 1).get(0).tipo());
        assertEquals(-6_000, economia.historico(ana, 1).get(0).valor());
        assertTrue(economia.conferir());
    }

    @Test
    public void sacaSoValoresInteirosQueAContaTem() {
        assertEquals(Resultado.VALOR_INVALIDO,
                economia.sacar(pedido(), ana, 150).resposta().resultado());
        assertEquals(Resultado.VALOR_INVALIDO,
                economia.sacar(pedido(), ana, 0).resposta().resultado());
        assertEquals(Resultado.VALOR_INVALIDO,
                economia.sacar(pedido(), ana, -100).resposta().resultado());
        Pedido recusado = pedido();
        assertEquals(Resultado.SALDO_INSUFICIENTE,
                economia.sacar(recusado, ana, 10_100).resposta().resultado());
        assertFalse("recusa não deve ocupar o arquivo", economia.pedidoAtendido(recusado));
        assertEquals(10_000, saldo(ana));
    }

    @Test
    public void limiteDeSaqueValePorDia() {
        economia.ajustar(ana, 2_000_000, "admin", "teste");
        assertTrue(economia.sacar(pedido(), ana, 500_000).resposta().sucesso());
        assertEquals(0, economia.disponivelParaSaque(ana));
        assertEquals(Resultado.LIMITE_EXCEDIDO,
                economia.sacar(pedido(), ana, 100).resposta().resultado());
        assertEquals("o limite é de cada conta", 500_000, economia.disponivelParaSaque(bia));
        tick += Relogio.TICKS_POR_DIA;
        assertEquals(500_000, economia.disponivelParaSaque(ana));
        assertTrue(economia.sacar(pedido(), ana, 100).resposta().sucesso());
    }

    @Test
    public void repetirOSaqueNaoEntregaNotasDeNovo() {
        Pedido mesmo = pedido();
        Economia.Saque primeiro = economia.sacar(mesmo, ana, 2_000);
        Economia.Saque segundo = economia.sacar(mesmo, ana, 2_000);
        assertEquals(primeiro.resposta(), segundo.resposta());
        assertTrue(segundo.notas().isEmpty());
        assertEquals(8_000, saldo(ana));
        assertEquals(Resultado.PEDIDO_CONFLITANTE,
                economia.sacar(mesmo, ana, 3_000).resposta().resultado());
    }

    @Test
    public void copiasENotasInventadasNaoValemNada() {
        Cedulas.Maco vintes = economia.sacar(pedido(), ana, 6_000).notas().get(0);

        Pedido primeiro = pedido();
        Economia.Deposito dois = economia.depositar(primeiro, ana, List.of(maco(vintes, 2)));
        assertEquals(4_000, dois.total());
        assertEquals(8_000, saldo(ana));

        // Sobrou 1 nota na série: de 64 cópias, só 1 é aceita.
        Economia.Deposito copias = economia.depositar(pedido(), ana, List.of(maco(vintes, 64)));
        assertEquals(List.of(maco(vintes, 1)), copias.aceitas());
        assertEquals(10_000, saldo(ana));

        assertEquals(Resultado.NAO_ENCONTRADA, economia.depositar(pedido(), ana,
                List.of(maco(vintes, 1))).resposta().resultado());
        assertEquals(Resultado.NAO_ENCONTRADA, economia.depositar(pedido(), ana,
                List.of(new Cedulas.Maco(UUID.randomUUID(), 100, 64))).resposta().resultado());
        assertEquals(10_000, saldo(ana));
        assertTrue(economia.conferir());
    }

    @Test
    public void trocarOValorDaNotaNaoMudaOQueElaVale() {
        Cedulas.Maco vinte = economia.sacar(pedido(), ana, 2_000).notas().get(0);
        assertEquals(Resultado.NAO_ENCONTRADA, economia.depositar(pedido(), ana,
                List.of(new Cedulas.Maco(vinte.serie(), 100, 1))).resposta().resultado());
        assertEquals(Resultado.PEDIDO_INVALIDO, economia.depositar(pedido(), ana,
                List.of(new Cedulas.Maco(vinte.serie(), 500, 1))).resposta().resultado());
        assertEquals(Resultado.PEDIDO_INVALIDO, economia.depositar(pedido(), ana,
                List.of(new Cedulas.Maco(vinte.serie(), 20, -1))).resposta().resultado());
    }

    @Test
    public void macosRepetidosNaLinhaContamJuntos() {
        Cedulas.Maco vintes = economia.sacar(pedido(), ana, 6_000).notas().get(0);
        Economia.Deposito d = economia.depositar(pedido(), ana,
                List.of(maco(vintes, 2), maco(vintes, 2)));
        assertEquals(6_000, d.total());
        assertEquals(10_000, saldo(ana));
    }

    @Test
    public void repetirODepositoNaoCreditaDeNovo() {
        Cedulas.Maco vintes = economia.sacar(pedido(), ana, 6_000).notas().get(0);
        Pedido mesmo = pedido();
        assertEquals(2_000, economia.depositar(mesmo, ana, List.of(maco(vintes, 1))).total());
        Economia.Deposito repetido = economia.depositar(mesmo, ana, List.of(maco(vintes, 1)));
        assertTrue(repetido.resposta().sucesso());
        assertEquals(0, repetido.total());
        assertTrue("nada é retirado do jogador na repetição", repetido.aceitas().isEmpty());
        assertEquals(6_000, saldo(ana));
    }

    @Test
    public void notaPodeSerDepositadaPorOutraPessoa() {
        List<Cedulas.Maco> notas = economia.sacar(pedido(), ana, 2_000).notas();
        assertEquals(2_000, economia.depositar(pedido(), bia, notas).total());
        assertEquals(8_000, saldo(ana));
        assertEquals(12_000, saldo(bia));
    }

    @Test
    public void outroModPodeCancelarSaqueEDeposito() {
        List<Cedulas.Maco> notas = economia.sacar(pedido(), ana, 2_000).notas();
        cancelar = true;
        Economia.Saque saque = economia.sacar(pedido(), ana, 2_000);
        assertEquals(Resultado.CANCELADA, saque.resposta().resultado());
        assertTrue(saque.notas().isEmpty());
        Economia.Deposito deposito = economia.depositar(pedido(), ana, notas);
        assertEquals(Resultado.CANCELADA, deposito.resposta().resultado());
        assertTrue(deposito.aceitas().isEmpty());
        assertEquals(8_000, saldo(ana));
        cancelar = false;
        assertEquals(2_000, economia.depositar(pedido(), ana, notas).total());
    }

    @Test
    public void economiaBloqueadaNaoMexeComNotas() {
        List<Cedulas.Maco> notas = economia.sacar(pedido(), ana, 2_000).notas();
        economia.bloquear("teste");
        assertEquals(Resultado.BLOQUEADO,
                economia.sacar(pedido(), ana, 2_000).resposta().resultado());
        assertEquals(Resultado.BLOQUEADO,
                economia.depositar(pedido(), ana, notas).resposta().resultado());
    }

    @Test
    public void asSeriesContinuamValendoDepoisDeRecarregarEDeMuitosDias() {
        Cedulas.Maco vinte = economia.sacar(pedido(), ana, 2_000).notas().get(0);
        economia.sacar(pedido(), bia, 1_000);
        tick += Relogio.TICKS_POR_DIA * (Economia.DIAS_DE_RETENCAO + 5L);
        economia.podar();
        Economia outra = new Economia(RegrasEconomia.padrao().comSaldoInicial(10_000), () -> tick, Vigia.NENHUM);
        outra.restaurar(economia.exportar());
        assertTrue(outra.conferir());
        assertEquals(2_000, outra.depositar(pedido(), ana, List.of(vinte)).total());
        assertEquals(10_000, outra.saldo(ana).orElseThrow());
    }

    @Test
    public void limiteDoDiaContinuaDepoisDeRecarregar() {
        economia.ajustar(ana, 2_000_000, "admin", "teste");
        economia.sacar(pedido(), ana, 400_000);
        Economia outra = new Economia(RegrasEconomia.padrao().comSaldoInicial(10_000), () -> tick, Vigia.NENHUM);
        outra.restaurar(economia.exportar());
        assertEquals(100_000, outra.disponivelParaSaque(ana));
    }

    /** Muitos saques e depósitos ao acaso, com cópias: o dinheiro nunca aumenta. */
    @Test
    public void nenhumaSequenciaDeSaquesEDepositosCriaDinheiro() {
        Random sorte = new Random(7);
        List<Cedulas.Maco> vistas = new ArrayList<>();
        economia.ajustar(ana, 100_000, "admin", "teste");
        long total = economia.indicadoresDeHoje().emCirculacao();
        long emNotas = 0;
        for (int i = 0; i < 3_000; i++) {
            IdConta quem = sorte.nextBoolean() ? ana : bia;
            if (sorte.nextBoolean()) {
                Economia.Saque s = economia.sacar(pedido(), quem, 100L * (1 + sorte.nextInt(200)));
                vistas.addAll(s.notas());
                emNotas += soma(s.notas());
            } else if (!vistas.isEmpty()) {
                Cedulas.Maco m = vistas.get(sorte.nextInt(vistas.size()));
                Economia.Deposito d = economia.depositar(pedido(), quem,
                        List.of(maco(m, 1 + sorte.nextInt(30))));
                emNotas -= d.total();
                assertTrue(emNotas >= 0);
            }
            if (i % 500 == 499) {
                tick += Relogio.TICKS_POR_DIA;
            }
            assertTrue(economia.conferir());
            assertEquals(total, saldo(ana) + saldo(bia) + emNotas);
        }
        Indicadores hoje = economia.indicadoresDeHoje();
        assertEquals(total, hoje.emCirculacao());
    }

    @Test
    public void migrarAContaNaoZeraOLimiteDoDia() {
        economia.ajustar(ana, 1_000_000, "dono", "x");
        assertTrue(economia.sacar(pedido(), ana, 500_000).resposta().sucesso());
        assertTrue(economia.migrar(ana, bia, "dono").sucesso());
        assertEquals(0, economia.disponivelParaSaque(bia));
    }

    @Test
    public void quintoEnvioEm30SegundosBloqueiaPor2Minutos() {
        long[] agora = {1_000_000};
        LimiteDeEnvios limite = new LimiteDeEnvios(() -> agora[0]);
        for (int i = 0; i < 5; i++) {
            assertEquals("envio " + (i + 1), 0, limite.segundosDeEspera(ana));
            limite.anotar(ana);
            agora[0] += 1_000;
        }
        assertEquals(119, limite.segundosDeEspera(ana));
        assertEquals("só quem enviou demais", 0, limite.segundosDeEspera(bia));
        agora[0] += 118_999;
        assertEquals(1, limite.segundosDeEspera(ana));
        agora[0] += 1;
        assertEquals(0, limite.segundosDeEspera(ana));
        // Depois do bloqueio a contagem recomeça do zero.
        limite.anotar(ana);
        assertEquals(0, limite.segundosDeEspera(ana));
    }

    @Test
    public void enviosEspacadosNaoBloqueiam() {
        long[] agora = {0};
        LimiteDeEnvios limite = new LimiteDeEnvios(() -> agora[0]);
        for (int i = 0; i < 50; i++) {
            assertEquals(0, limite.segundosDeEspera(ana));
            limite.anotar(ana);
            agora[0] += 7_500;   // 4 envios a cada 30 segundos
        }
    }
}
