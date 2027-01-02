package io.github.yure_ks.kscash.servidor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.yure_ks.kscash.nucleo.Empresa;
import io.github.yure_ks.kscash.nucleo.Oscilacao;
import io.github.yure_ks.kscash.nucleo.RegrasBolsa;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * O arquivo {@code kscash/bolsa.json} do mundo, que o administrador pode editar. Os preços
 * aparecem em K$. Um arquivo com erro não é apagado: a bolsa usa os valores padrão e o
 * administrador é avisado.
 */
public final class ConfiguracaoDaBolsa {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private record EmpresaNoArquivo(String id, String nome, String setor, String oscilacao,
                                    BigDecimal precoInicial) {
    }

    private record NoArquivo(Integer atualizacaoEmSegundos, BigDecimal corretagemPorCento,
                             List<EmpresaNoArquivo> empresas) {
    }

    /** @param problema null se o arquivo foi lido (ou criado) sem erro */
    public record Leitura(RegrasBolsa regras, String problema) {
    }

    public static Leitura carregar(Path pasta) {
        Path arquivo = pasta.resolve("bolsa.json");
        try {
            if (!Files.exists(arquivo)) {
                Files.createDirectories(pasta);
                Files.writeString(arquivo, texto(RegrasBolsa.padrao()), StandardCharsets.UTF_8);
                return new Leitura(RegrasBolsa.padrao(), null);
            }
            return new Leitura(ler(Files.readString(arquivo, StandardCharsets.UTF_8)), null);
        } catch (IOException | RuntimeException erro) {
            String motivo = erro.getMessage();
            return new Leitura(RegrasBolsa.padrao(),
                    motivo == null ? erro.getClass().getSimpleName() : motivo);
        }
    }

    private static RegrasBolsa ler(String texto) {
        NoArquivo lido = GSON.fromJson(texto, NoArquivo.class);
        if (lido == null || lido.atualizacaoEmSegundos() == null
                || lido.corretagemPorCento() == null || lido.empresas() == null) {
            throw new IllegalArgumentException("faltam campos no bolsa.json");
        }
        List<Empresa> empresas = new ArrayList<>();
        for (EmpresaNoArquivo e : lido.empresas()) {
            if (e == null || e.precoInicial() == null || e.oscilacao() == null) {
                throw new IllegalArgumentException("empresa incompleta no bolsa.json");
            }
            Empresa empresa = new Empresa(e.id(), e.nome(), e.setor(),
                    Oscilacao.valueOf(e.oscilacao()), centesimos(e.precoInicial()));
            if (!empresa.valida()) {
                throw new IllegalArgumentException("empresa inválida no bolsa.json: " + e.id());
            }
            empresas.add(empresa);
        }
        return new RegrasBolsa(Math.toIntExact(centesimos(lido.corretagemPorCento())),
                lido.atualizacaoEmSegundos(), empresas);
    }

    /** 12.34 vira 1234. */
    private static long centesimos(BigDecimal valor) {
        return valor.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static String texto(RegrasBolsa regras) {
        return GSON.toJson(new NoArquivo(regras.segundosDeAtualizacao(),
                BigDecimal.valueOf(regras.corretagem(), 2),
                regras.empresas().stream().map(e -> new EmpresaNoArquivo(e.id(), e.nome(),
                        e.setor(), e.oscilacao().name(),
                        BigDecimal.valueOf(e.precoInicial(), 2))).toList()));
    }

    private ConfiguracaoDaBolsa() {
    }
}
