package io.github.yure_ks.kscash.servidor;

import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.nucleo.Cartoes;
import io.github.yure_ks.kscash.nucleo.Senhas;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class TelefoneTest {
    @Rule
    public final TemporaryFolder pastas = new TemporaryFolder();

    private long agora = 1_000_000;
    private final UUID ana = new UUID(1, 1);
    private final UUID bia = new UUID(1, 2);

    private Senhas senhas() {
        return new Senhas(() -> agora);
    }

    private Path pasta() {
        return pastas.getRoot().toPath().resolve("kscash");
    }

    @Test
    public void cartaoNovoCancelaOAnterior() {
        Cartoes cartoes = new Cartoes(new Random(1));
        assertTrue(cartoes.numeroDe(ana).isEmpty());
        assertFalse(cartoes.vale(ana, null));
        String primeiro = cartoes.emitir(ana);
        assertTrue(primeiro.matches("9057[0-9]{12}"));
        assertTrue(cartoes.vale(ana, primeiro));
        assertFalse(cartoes.vale(bia, primeiro));
        String segundo = cartoes.emitir(ana);
        assertNotEquals(primeiro, segundo);
        assertFalse(cartoes.vale(ana, primeiro));
        assertTrue(cartoes.vale(ana, segundo));
        assertTrue(cartoes.cancelar(ana));
        assertFalse(cartoes.cancelar(ana));
        assertFalse(cartoes.vale(ana, segundo));
        assertEquals("9057 1234 5678 9012", Cartoes.formatar("9057123456789012"));
    }

    @Test
    public void duasContasNuncaTemOMesmoNumero() {
        // Um sorteio que repete o primeiro número antes de dar outro.
        Random repete = new Random() {
            private int vezes;

            @Override
            public int nextInt(int limite) {
                return vezes++ < 24 ? 0 : 1;
            }
        };
        Cartoes cartoes = new Cartoes(repete);
        assertNotEquals(cartoes.emitir(ana), cartoes.emitir(bia));
    }

    @Test
    public void cartoesSaoGravadosEUmArquivoRuimEPostoDeLado() throws IOException {
        ArquivoDoTelefone arquivo = new ArquivoDoTelefone(pasta());
        assertTrue(arquivo.carregarCartoes().isEmpty());
        Cartoes cartoes = new Cartoes(new Random(1));
        String numero = cartoes.emitir(ana);
        arquivo.salvarCartoes(cartoes.exportar());
        Cartoes relidos = new Cartoes(new Random(2));
        relidos.restaurar(arquivo.carregarCartoes());
        assertTrue(relidos.vale(ana, numero));

        Files.writeString(pasta().resolve("cartoes.json"), "{ estragado");
        try {
            arquivo.carregarCartoes();
            fail("Leu um arquivo estragado");
        } catch (IOException esperado) {
            assertTrue(esperado.getMessage().contains("cartoes.json"));
        }
        assertTrue(arquivo.carregarCartoes().isEmpty());
        try (var arquivos = Files.list(pasta())) {
            assertTrue(arquivos.anyMatch(
                    p -> p.getFileName().toString().startsWith("cartoes-danificado-")));
        }
    }

    @Test
    public void senhaTemDeQuatroASeisNumeros() {
        Senhas senhas = senhas();
        for (String ruim : new String[]{null, "", "123", "1234567", "12a4", " 1234", "１２３４"}) {
            assertEquals(Senhas.Resultado.FORMATO_INVALIDO, senhas.criar(ana, ruim));
        }
        assertFalse(senhas.existe(ana));
        assertEquals(Senhas.Resultado.OK, senhas.criar(ana, "0000"));
        assertEquals(Senhas.Resultado.OK, senhas.criar(bia, "123456"));
    }

    @Test
    public void senhaNaoETrocadaPorCriarDeNovo() {
        Senhas senhas = senhas();
        senhas.criar(ana, "1234");
        assertEquals(Senhas.Resultado.JA_EXISTE, senhas.criar(ana, "9999"));
        assertEquals(Senhas.Resultado.OK, senhas.conferir(ana, "1234"));
        assertEquals(Senhas.Resultado.ERRADA, senhas.conferir(ana, "9999"));
    }

    @Test
    public void trocarSenhaExigeAAtual() {
        Senhas senhas = senhas();
        assertEquals(Senhas.Resultado.SEM_SENHA, senhas.trocar(ana, "1234", "5678"));
        senhas.criar(ana, "1234");
        // Nova senha mal escrita não gasta tentativa.
        assertEquals(Senhas.Resultado.FORMATO_INVALIDO, senhas.trocar(ana, "0000", "12"));
        assertEquals(3, senhas.tentativasRestantes(ana));
        assertEquals(Senhas.Resultado.ERRADA, senhas.trocar(ana, "0000", "5678"));
        assertEquals(2, senhas.tentativasRestantes(ana));
        assertEquals(Senhas.Resultado.OK, senhas.trocar(ana, "1234", "5678"));
        assertEquals(Senhas.Resultado.ERRADA, senhas.conferir(ana, "1234"));
        assertEquals(Senhas.Resultado.OK, senhas.conferir(ana, "5678"));
    }

    @Test
    public void errarATrocaTambemBloqueia() {
        Senhas senhas = senhas();
        senhas.criar(ana, "1234");
        senhas.trocar(ana, "0000", "5678");
        senhas.trocar(ana, "0000", "5678");
        assertEquals(Senhas.Resultado.BLOQUEOU, senhas.trocar(ana, "0000", "5678"));
        assertEquals(Senhas.Resultado.BLOQUEADA, senhas.trocar(ana, "1234", "5678"));
        agora += Senhas.BLOQUEIO_MILIS;
        assertEquals(Senhas.Resultado.OK, senhas.conferir(ana, "1234"));
    }

    @Test
    public void tresErrosBloqueiamPorDezMinutos() {
        Senhas senhas = senhas();
        senhas.criar(ana, "1234");
        assertEquals(Senhas.Resultado.ERRADA, senhas.conferir(ana, "0000"));
        assertEquals(2, senhas.tentativasRestantes(ana));
        assertEquals(Senhas.Resultado.ERRADA, senhas.conferir(ana, "0000"));
        assertEquals(Senhas.Resultado.BLOQUEOU, senhas.conferir(ana, "0000"));

        // Nem a senha certa passa durante o bloqueio.
        assertEquals(Senhas.Resultado.BLOQUEADA, senhas.conferir(ana, "1234"));
        agora += Senhas.BLOQUEIO_MILIS - 1;
        assertEquals(Senhas.Resultado.BLOQUEADA, senhas.conferir(ana, "1234"));
        agora += 1;
        assertEquals(3, senhas.tentativasRestantes(ana));
        assertEquals(Senhas.Resultado.OK, senhas.conferir(ana, "1234"));
    }

    @Test
    public void acertarZeraOsErros() {
        Senhas senhas = senhas();
        senhas.criar(ana, "1234");
        senhas.conferir(ana, "0000");
        senhas.conferir(ana, "0000");
        assertEquals(Senhas.Resultado.OK, senhas.conferir(ana, "1234"));
        assertEquals(Senhas.Resultado.ERRADA, senhas.conferir(ana, "0000"));
        assertEquals(2, senhas.tentativasRestantes(ana));
    }

    @Test
    public void senhasGravadasNaoContemASenhaEVoltamIguais() throws IOException {
        Senhas senhas = senhas();
        senhas.criar(ana, "482913");
        senhas.criar(bia, "482913");
        for (int i = 0; i < 3; i++) {
            senhas.conferir(bia, "0000");
        }
        ArquivoDoTelefone arquivo = new ArquivoDoTelefone(pasta());
        arquivo.salvarSenhas(senhas.exportar());

        String texto = Files.readString(pasta().resolve("senhas.json"));
        assertFalse(texto.contains("482913"));
        // Cada conta tem o seu sorteio: senhas iguais não ficam iguais no arquivo.
        assertFalse(senhas.exportar().get(ana).hash().equals(senhas.exportar().get(bia).hash()));

        Senhas lidas = senhas();
        lidas.restaurar(new ArquivoDoTelefone(pasta()).carregarSenhas());
        assertEquals(Senhas.Resultado.OK, lidas.conferir(ana, "482913"));
        assertEquals("o bloqueio continua depois de reabrir",
                Senhas.Resultado.BLOQUEADA, lidas.conferir(bia, "482913"));
    }

    @Test
    public void senhasDanificadasNaoSaoAceitasNemSobrescritas() throws IOException {
        Senhas senhas = senhas();
        senhas.criar(ana, "1234");
        ArquivoDoTelefone arquivo = new ArquivoDoTelefone(pasta());
        arquivo.salvarSenhas(senhas.exportar());
        senhas.criar(bia, "5678");
        arquivo.salvarSenhas(senhas.exportar());
        Files.writeString(pasta().resolve("senhas.json"), "lixo");

        try {
            arquivo.carregarSenhas();
            fail("devia recusar");
        } catch (IOException esperado) {
            senhas.tornarIndisponivel();
        }
        assertEquals(Senhas.Resultado.INDISPONIVEL, senhas.criar(ana, "0000"));
        assertEquals(Senhas.Resultado.INDISPONIVEL, senhas.conferir(ana, "1234"));

        senhas.restaurar(arquivo.restaurarSenhas());
        assertEquals(Senhas.Resultado.OK, senhas.conferir(ana, "1234"));
        assertFalse("a cópia é a gravação anterior", senhas.existe(bia));
        assertEquals(Senhas.Resultado.OK,
                new ArquivoDoTelefone(pasta()).carregarSenhas().containsKey(ana)
                        ? Senhas.Resultado.OK : Senhas.Resultado.SEM_SENHA);
    }

    @Test
    public void sumirComOArquivoDeSenhasNaoLiberaCriarOutra() throws IOException {
        ArquivoDoTelefone arquivo = new ArquivoDoTelefone(pasta());
        Senhas senhas = senhas();
        senhas.criar(ana, "1234");
        arquivo.salvarSenhas(senhas.exportar());
        arquivo.salvarSenhas(senhas.exportar());
        Files.delete(pasta().resolve("senhas.json"));
        try {
            arquivo.carregarSenhas();
            fail("devia recusar");
        } catch (IOException esperado) {
            // certo
        }
    }

    @Test
    public void redefinirESenhaNaMigracao() {
        Senhas senhas = senhas();
        senhas.criar(ana, "1234");
        senhas.mover(ana, bia);
        assertFalse(senhas.existe(ana));
        assertEquals(Senhas.Resultado.OK, senhas.conferir(bia, "1234"));
        assertTrue(senhas.remover(bia));
        assertFalse(senhas.remover(bia));
        assertEquals(Senhas.Resultado.SEM_SENHA, senhas.conferir(bia, "1234"));
    }

    private static CaixaDeAvisos.Aviso aviso(long tick) {
        return new CaixaDeAvisos.Aviso(tick, "recebeu", tick * 100, "Bia", "");
    }

    @Test
    public void avisosGuardamOsTrintaMaisNovos() {
        CaixaDeAvisos caixa = new CaixaDeAvisos();
        for (int i = 1; i <= 40; i++) {
            caixa.adicionar(ana, aviso(i), false);
        }
        assertEquals(30, caixa.de(ana).size());
        assertEquals(40, caixa.de(ana).get(0).tick());
        assertEquals(30, caixa.naoLidos(ana));
        assertEquals(30, caixa.entregar(ana));
        assertEquals(0, caixa.entregar(ana));
        assertEquals("entregar não é ler", 30, caixa.naoLidos(ana));
        caixa.marcarLidos(ana);
        assertEquals(0, caixa.naoLidos(ana));
    }

    @Test
    public void avisosVoltamDepoisDeReabrir() throws IOException {
        CaixaDeAvisos caixa = new CaixaDeAvisos();
        caixa.adicionar(ana, aviso(1), true);
        caixa.adicionar(ana, aviso(2), false);
        ArquivoDoTelefone arquivo = new ArquivoDoTelefone(pasta());
        arquivo.salvarAvisos(caixa.exportar());

        CaixaDeAvisos lida = new CaixaDeAvisos();
        lida.restaurar(new ArquivoDoTelefone(pasta()).carregarAvisos());
        assertEquals(caixa.de(ana), lida.de(ana));
        assertEquals(2, lida.naoLidos(ana));
        assertEquals(1, lida.entregar(ana));
    }

    @Test
    public void avisosIlegiveisSaoGuardadosAParte() throws IOException {
        Files.createDirectories(pasta());
        Files.writeString(pasta().resolve("avisos.json"), "{\"versao\":1,\"dados\":{\"x\":");
        ArquivoDoTelefone arquivo = new ArquivoDoTelefone(pasta());
        try {
            arquivo.carregarAvisos();
            fail("devia avisar");
        } catch (IOException esperado) {
            // certo
        }
        assertTrue(arquivo.carregarAvisos().isEmpty());
        try (var arquivos = Files.list(pasta())) {
            assertTrue(arquivos.anyMatch(a -> a.getFileName().toString()
                    .startsWith("avisos-danificado-")));
        }
    }

    @Test
    public void avisosAcompanhamAMigracao() {
        CaixaDeAvisos caixa = new CaixaDeAvisos();
        caixa.adicionar(ana, aviso(1), true);
        caixa.adicionar(bia, aviso(2), true);
        caixa.mover(ana, bia);
        assertTrue(caixa.de(ana).isEmpty());
        assertEquals(2, caixa.de(bia).size());
        assertEquals(2, caixa.de(bia).get(0).tick());
    }
}
