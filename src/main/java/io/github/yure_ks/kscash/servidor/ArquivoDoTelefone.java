package io.github.yure_ks.kscash.servidor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.nucleo.Senhas;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Grava as senhas ({@code senhas.json}), os avisos ({@code avisos.json}) e os números dos
 * cartões ({@code cartoes.json}), separados do dinheiro: restaurar uma cópia da economia não
 * mexe neles.
 */
public final class ArquivoDoTelefone {
    private static final int VERSAO = 1;
    private static final Type SENHAS =
            new TypeToken<LinkedHashMap<UUID, Senhas.Guardada>>() { }.getType();
    private static final Type AVISOS =
            new TypeToken<LinkedHashMap<UUID, CaixaDeAvisos.Caixa>>() { }.getType();
    private static final Type CARTOES =
            new TypeToken<LinkedHashMap<UUID, String>>() { }.getType();

    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();
    private final Path pasta;
    private final Path senhas;
    private final Path senhasAnteriores;
    private final Path avisos;
    private final Path cartoes;

    public ArquivoDoTelefone(Path pasta) {
        this.pasta = pasta;
        this.senhas = pasta.resolve("senhas.json");
        this.senhasAnteriores = pasta.resolve("senhas.bak.json");
        this.avisos = pasta.resolve("avisos.json");
        this.cartoes = pasta.resolve("cartoes.json");
    }

    /**
     * @return as senhas gravadas; vazio num mundo novo
     * @throws IOException se o arquivo está danificado ou sumiu
     */
    public Map<UUID, Senhas.Guardada> carregarSenhas() throws IOException {
        if (!Files.exists(senhas)) {
            if (Files.exists(senhasAnteriores)) {
                throw new IOException("o arquivo senhas.json sumiu");
            }
            return new LinkedHashMap<>();
        }
        return lerSenhas(senhas);
    }

    /** Grava, guardando a versão anterior em {@code senhas.bak.json}. */
    public void salvarSenhas(Map<UUID, Senhas.Guardada> gravar) throws IOException {
        Files.createDirectories(pasta);
        if (Files.exists(senhas)) {
            Files.copy(senhas, senhasAnteriores, StandardCopyOption.REPLACE_EXISTING);
        }
        gravar(senhas, gson.toJsonTree(gravar, SENHAS));
    }

    /** Volta à versão anterior das senhas, guardando o arquivo com problema. */
    public Map<UUID, Senhas.Guardada> restaurarSenhas() throws IOException {
        if (!Files.exists(senhasAnteriores)) {
            throw new IOException("não há cópia das senhas");
        }
        Map<UUID, Senhas.Guardada> copia = lerSenhas(senhasAnteriores);
        guardarDanificado(senhas, "senhas");
        Files.copy(senhasAnteriores, senhas, StandardCopyOption.REPLACE_EXISTING);
        return copia;
    }

    /** Um arquivo de avisos ilegível é guardado à parte e a caixa começa vazia. */
    public Map<UUID, CaixaDeAvisos.Caixa> carregarAvisos() throws IOException {
        if (!Files.exists(avisos)) {
            return new LinkedHashMap<>();
        }
        try {
            Map<UUID, CaixaDeAvisos.Caixa> lidos = gson.fromJson(dados(avisos), AVISOS);
            for (CaixaDeAvisos.Caixa caixa : lidos.values()) {
                if (caixa == null || caixa.avisos() == null) {
                    throw new IOException("aviso incompleto");
                }
            }
            return lidos;
        } catch (IOException | RuntimeException erro) {
            guardarDanificado(avisos, "avisos");
            throw new IOException("avisos.json ilegível; os avisos antigos foram guardados à parte",
                    erro);
        }
    }

    public void salvarAvisos(Map<UUID, CaixaDeAvisos.Caixa> gravar) throws IOException {
        Files.createDirectories(pasta);
        gravar(avisos, gson.toJsonTree(gravar, AVISOS));
    }

    /**
     * Um arquivo de cartões ilegível é guardado à parte e todos recebem um cartão novo no
     * próximo uso do caixa. A senha continua sendo pedida.
     */
    public Map<UUID, String> carregarCartoes() throws IOException {
        if (!Files.exists(cartoes)) {
            return new LinkedHashMap<>();
        }
        try {
            Map<UUID, String> lidos = gson.fromJson(dados(cartoes), CARTOES);
            if (lidos.containsValue(null)) {
                throw new IOException("cartão sem número");
            }
            return lidos;
        } catch (IOException | RuntimeException erro) {
            guardarDanificado(cartoes, "cartoes");
            throw new IOException("cartoes.json ilegível; os cartões antigos foram cancelados",
                    erro);
        }
    }

    public void salvarCartoes(Map<UUID, String> gravar) throws IOException {
        Files.createDirectories(pasta);
        gravar(cartoes, gson.toJsonTree(gravar, CARTOES));
    }

    private Map<UUID, Senhas.Guardada> lerSenhas(Path origem) throws IOException {
        try {
            Map<UUID, Senhas.Guardada> lidas = gson.fromJson(dados(origem), SENHAS);
            for (Senhas.Guardada guardada : lidas.values()) {
                Base64.getDecoder().decode(guardada.sal());
                Base64.getDecoder().decode(guardada.hash());
            }
            return lidas;
        } catch (RuntimeException erro) {
            throw new IOException("senhas ilegíveis (" + erro.getClass().getSimpleName() + ")", erro);
        }
    }

    private com.google.gson.JsonElement dados(Path origem) throws IOException {
        JsonObject raiz = JsonParser.parseString(Files.readString(origem)).getAsJsonObject();
        if (raiz.get("versao").getAsInt() != VERSAO || !raiz.get("dados").isJsonObject()) {
            throw new IOException("formato desconhecido em " + origem.getFileName());
        }
        return raiz.get("dados");
    }

    private void gravar(Path destino, com.google.gson.JsonElement dados) throws IOException {
        JsonObject raiz = new JsonObject();
        raiz.addProperty("versao", VERSAO);
        raiz.add("dados", dados);
        Path temporario = destino.resolveSibling(destino.getFileName() + ".tmp");
        Files.writeString(temporario, gson.toJson(raiz));
        try {
            Files.move(temporario, destino, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException semSuporte) {
            Files.move(temporario, destino, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void guardarDanificado(Path arquivo, String nome) throws IOException {
        if (Files.exists(arquivo)) {
            String quando = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
                    .format(LocalDateTime.now());
            Files.move(arquivo, pasta.resolve(nome + "-danificado-" + quando + ".json"));
        }
    }
}
