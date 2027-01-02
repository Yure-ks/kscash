package io.github.yure_ks.kscash.servidor;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Estado;
import io.github.yure_ks.kscash.nucleo.Transacao;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Os arquivos do KScash dentro da pasta do mundo:
 * <pre>
 * kscash/economia.json             dados atuais
 * kscash/copias/economia-1.json    cópia anterior (até 5; a 1 é a mais recente)
 * kscash/historico/2026-12.jsonl   todas as transações, um arquivo por mês
 * </pre>
 * Versão 1 (até o KScash 0.6): sem notas. Versão 2: com séries de notas e saques do dia.
 * Versão 3: com a bolsa.
 * Um KScash antigo recusa arquivos mais novos, para não apagar o que não conhece.
 */
public final class Armazenamento {
    public static final int VERSAO = 3;
    public static final int COPIAS = 5;

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final Gson gson = new Gson();
    private final Path pasta;
    private final Path arquivo;

    public Armazenamento(Path pasta) {
        this.pasta = pasta;
        this.arquivo = pasta.resolve("economia.json");
    }

    public enum Situacao {
        /** Mundo sem dados do KScash. */
        NOVO,
        OK,
        /** Existem dados, mas não podem ser lidos. Nada deve ser gravado por cima. */
        DANIFICADO
    }

    public record Leitura(Situacao situacao, Estado estado, String problema) {
        private static Leitura danificado(String problema) {
            return new Leitura(Situacao.DANIFICADO, null, problema);
        }
    }

    /** @param problema null se a cópia está boa */
    public record Copia(int numero, String gravadaEm, String problema) {
    }

    public Leitura carregar() {
        if (Files.exists(arquivo)) {
            return ler(arquivo);
        }
        for (int i = 1; i <= COPIAS; i++) {
            if (Files.exists(copia(i))) {
                return Leitura.danificado("o arquivo economia.json sumiu");
            }
        }
        return new Leitura(Situacao.NOVO, null, null);
    }

    public Leitura lerCopia(int numero) {
        if (numero < 1 || numero > COPIAS || !Files.exists(copia(numero))) {
            return Leitura.danificado("essa cópia não existe");
        }
        return ler(copia(numero));
    }

    public List<Copia> copias() {
        List<Copia> copias = new ArrayList<>();
        for (int i = 1; i <= COPIAS; i++) {
            if (!Files.exists(copia(i))) {
                continue;
            }
            String quando = "?";
            try {
                quando = DATA.format(LocalDateTime.ofInstant(
                        Files.getLastModifiedTime(copia(i)).toInstant(),
                        java.time.ZoneId.systemDefault()));
            } catch (IOException ignorado) {
                // A data é só informativa.
            }
            copias.add(new Copia(i, quando, ler(copia(i)).problema()));
        }
        return copias;
    }

    /**
     * Grava num arquivo temporário e só então o coloca no lugar do anterior, que vira a
     * cópia 1. Uma queda no meio não deixa o arquivo principal pela metade.
     */
    public void salvar(Estado estado) throws IOException {
        Files.createDirectories(pasta.resolve("copias"));
        JsonObject raiz = new JsonObject();
        raiz.addProperty("versao", VERSAO);
        raiz.add("dados", gson.toJsonTree(estado));

        Path temporario = pasta.resolve("economia.json.tmp");
        try (FileChannel canal = FileChannel.open(temporario, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer bytes = StandardCharsets.UTF_8.encode(gson.toJson(raiz));
            while (bytes.hasRemaining()) {
                canal.write(bytes);
            }
            canal.force(true);
        }
        girarCopias();
        try {
            Files.move(temporario, arquivo, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException semSuporte) {
            Files.move(temporario, arquivo, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Acrescenta as transações ao histórico do mês atual. */
    public void anotarHistorico(List<Transacao> transacoes) throws IOException {
        if (transacoes.isEmpty()) {
            return;
        }
        Path historico = pasta.resolve("historico");
        Files.createDirectories(historico);
        LocalDateTime agora = LocalDateTime.now();
        StringBuilder linhas = new StringBuilder();
        for (Transacao t : transacoes) {
            JsonObject linha = gson.toJsonTree(t).getAsJsonObject();
            linha.addProperty("gravadoEm", agora.withNano(0).toString());
            linhas.append(gson.toJson(linha)).append('\n');
        }
        Files.writeString(historico.resolve(DateTimeFormatter.ofPattern("yyyy-MM").format(agora)
                        + ".jsonl"), linhas, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /**
     * Acrescenta uma ação de administrador a {@code administracao.log}. O arquivo fica
     * fora dos dados da economia, então restaurar uma cópia não apaga o registro.
     */
    public void anotarAdministracao(String administrador, String comando, boolean feito)
            throws IOException {
        Files.createDirectories(pasta);
        String linha = LocalDateTime.now().withNano(0) + " | " + administrador + " | /" + comando
                + " | " + (feito ? "feito" : "recusado") + "\n";
        Files.writeString(pasta.resolve("administracao.log"), linha,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** Guarda o arquivo com problema, com outro nome, antes de uma restauração. */
    public void guardarDanificado() throws IOException {
        if (Files.exists(arquivo)) {
            String quando = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
                    .format(LocalDateTime.now());
            Files.move(arquivo, pasta.resolve("economia-danificado-" + quando + ".json"));
        }
    }

    private Path copia(int numero) {
        return pasta.resolve("copias").resolve("economia-" + numero + ".json");
    }

    private void girarCopias() throws IOException {
        if (!Files.exists(arquivo)) {
            return;
        }
        for (int i = COPIAS - 1; i >= 1; i--) {
            if (Files.exists(copia(i))) {
                Files.move(copia(i), copia(i + 1), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Files.copy(arquivo, copia(1), StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.COPY_ATTRIBUTES);
    }

    private Leitura ler(Path origem) {
        try {
            JsonObject raiz = JsonParser.parseString(Files.readString(origem)).getAsJsonObject();
            int versao = raiz.get("versao").getAsInt();
            if (versao < 1 || versao > VERSAO) {
                return Leitura.danificado(versao > VERSAO
                        ? "feito por uma versão mais nova do KScash"
                        : "versão de dados desconhecida");
            }
            JsonObject dados = raiz.getAsJsonObject("dados");
            if (versao == 1) {
                dados.add("series", new JsonArray());
                dados.add("saques", new JsonArray());
            }
            if (versao < 3) {
                dados.add("bolsa", gson.toJsonTree(Estado.Bolsa.VAZIA));
            }
            Estado estado = gson.fromJson(dados, Estado.class);
            Economia.conferirEstado(estado);
            return new Leitura(Situacao.OK, estado, null);
        } catch (IOException | RuntimeException erro) {
            return Leitura.danificado("arquivo ilegível ou incompleto ("
                    + erro.getClass().getSimpleName() + ": " + erro.getMessage() + ")");
        }
    }
}
