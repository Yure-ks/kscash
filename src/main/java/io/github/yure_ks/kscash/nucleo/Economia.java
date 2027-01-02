package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.Credito;
import io.github.yure_ks.kscash.api.EstadoCobranca;
import io.github.yure_ks.kscash.api.Estorno;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Indicadores;
import io.github.yure_ks.kscash.api.Movimento;
import io.github.yure_ks.kscash.api.Operacao;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.SituacaoCobranca;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.api.Transferencia;
import io.github.yure_ks.kscash.api.Venda;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A única autoridade sobre o dinheiro. Toda mudança de saldo passa por aqui,
 * uma de cada vez. Os avisos ao {@link Vigia} são feitos fora do bloqueio.
 */
public final class Economia {
    public static final int TAMANHO_MAXIMO_MOTIVO = 100;
    public static final int TAMANHO_MAXIMO_PEDIDO = 128;
    /** Por quantos dias de Minecraft pedidos, cobranças encerradas e compras ficam guardados. */
    public static final int DIAS_DE_RETENCAO = 100;
    /** Quantos movimentos recentes de cada conta ficam guardados, além das compras recentes. */
    public static final int MOVIMENTOS_POR_CONTA = 200;

    private static final Pattern NOME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private static final Pattern MOD_ID = Pattern.compile("[a-z][a-z0-9_.-]{1,63}");
    private static final System.Logger LOG = System.getLogger("kscash");

    private final RegrasEconomia regras;
    private final Relogio relogio;
    private final Vigia vigia;

    private final LivroCaixa livro = new LivroCaixa();
    /** Preços e carteiras da bolsa; só usado sob o bloqueio desta classe. */
    private final Mercado mercado;
    private final Map<Pedido, Atendido> atendidos = new HashMap<>();
    private final Map<UUID, Guardada> cobrancas = new LinkedHashMap<>();
    private final Map<UUID, Long> estornado = new HashMap<>();
    private final Map<CreditoDoDia, Long> creditado = new HashMap<>();
    private final Map<Long, Dia> dias = new HashMap<>();
    /** Notas que ainda podem ser depositadas, por série: na ordem de {@link Cedulas#VALORES}. */
    private final Map<UUID, Serie> series = new LinkedHashMap<>();
    private final Map<SaqueDeHoje, Long> sacado = new HashMap<>();
    /** Contas de jogadores; a ordem vai da vista há mais tempo para a mais recente. */
    private final Map<IdConta, Cadastro> cadastros = new LinkedHashMap<>();
    private final List<Transacao> novas = new ArrayList<>();
    private long proximoNumero = 1;
    private long modificacoes;
    private boolean bloqueada;
    private String motivoDoBloqueio;

    public Economia(RegrasEconomia regras, Relogio relogio, Vigia vigia) {
        this(regras, relogio, vigia, RegrasBolsa.padrao(), new Random());
    }

    public Economia(RegrasEconomia regras, Relogio relogio, Vigia vigia, RegrasBolsa bolsa,
                    RandomGenerator acaso) {
        this.regras = regras;
        this.relogio = relogio;
        this.vigia = vigia;
        this.mercado = new Mercado(bolsa, acaso);
    }

    // ----- Contas -----

    /** Abre a conta e entrega o saldo inicial. Devolve false se ela já existia. */
    public boolean abrirConta(IdConta conta) {
        if (!contaValida(conta)) {
            throw new IllegalArgumentException("Conta inválida: " + conta);
        }
        Operacao operacao = new Operacao(TipoMovimento.SALDO_INICIAL, "kscash", IdConta.EMISSAO,
                conta, regras.saldoInicial(), "Saldo inicial");
        Resposta resposta = null;
        synchronized (this) {
            if (bloqueada || livro.existe(conta)) {
                return false;
            }
            livro.abrir(conta);
            Cadastro cadastro = new Cadastro();
            cadastros.put(conta, cadastro);
            modificacoes++;
            if (regras.saldoInicial() > 0) {
                resposta = efetuar(operacao);
                if (resposta.sucesso()) {
                    cadastro.saldoInicial = regras.saldoInicial();
                }
            }
        }
        if (resposta != null && resposta.sucesso()) {
            avisar(operacao, resposta.id());
        }
        return true;
    }

    /** Chamado quando um jogador entra: abre a conta na primeira vez e anota o nome. */
    public boolean registrarJogador(IdConta conta, String nome) {
        boolean nova = abrirConta(conta);
        synchronized (this) {
            Cadastro cadastro = cadastros.remove(conta);
            if (cadastro != null) {
                if (!bloqueada && !java.util.Objects.equals(cadastro.nome, nome)) {
                    modificacoes++;
                }
                cadastro.nome = nome;
                cadastros.put(conta, cadastro);
            }
        }
        return nova;
    }

    /** Cria um jogador fictício, para testar transferências sozinho. */
    public Resposta criarContaDeTeste(String nome) {
        if (nome == null || !NOME.matcher(nome).matches()) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        IdConta conta = IdConta.jogador(UUID.nameUUIDFromBytes(
                ("kscash-teste:" + nome.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8)));
        synchronized (this) {
            if (bloqueada) {
                return Resposta.falha(Resultado.BLOQUEADO);
            }
            if (procurarPorNome(nome).isPresent() || livro.existe(conta)) {
                return Resposta.falha(Resultado.PEDIDO_CONFLITANTE);
            }
        }
        registrarJogador(conta, nome);
        synchronized (this) {
            cadastros.get(conta).teste = true;
            modificacoes++;
        }
        return Resposta.ok(conta.uuid());
    }

    /**
     * Passa o saldo de uma conta antiga para a conta nova do mesmo jogador, que mudou de
     * nome. O saldo inicial dado à conta nova é retirado, para a troca não gerar dinheiro.
     * A conta antiga deixa de valer e as cobranças pendentes ligadas a ela são canceladas.
     * A conta de destino pode ser uma já migrada (o jogador voltou ao nome anterior):
     * ela volta a valer, sem receber outro saldo inicial.
     */
    public Resposta migrar(IdConta antiga, IdConta nova, String administrador) {
        if (!contaValida(antiga) || !contaValida(nova) || antiga.equals(nova)
                || administrador == null || administrador.isBlank()) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        List<Operacao> feitas = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        synchronized (this) {
            if (bloqueada) {
                return Resposta.falha(Resultado.BLOQUEADO);
            }
            if (!ativa(antiga) || !livro.existe(nova)) {
                return Resposta.falha(Resultado.CONTA_INEXISTENTE);
            }
            Cadastro velho = cadastros.get(antiga);
            Cadastro novo = cadastros.get(nova);
            novo.substituidaPor = null;
            long saldoAntigo = livro.saldo(antiga);
            long devolver = aDevolver(antiga, nova);
            String autor = "admin:" + administrador;
            if (saldoAntigo > 0) {
                feitas.add(new Operacao(TipoMovimento.MIGRACAO, autor, antiga, nova,
                        saldoAntigo, "Migração de conta"));
            }
            if (devolver > 0) {
                feitas.add(new Operacao(TipoMovimento.MIGRACAO, autor, nova, IdConta.EMISSAO,
                        devolver, "Migração: saldo inicial da conta nova devolvido"));
            }
            for (Operacao operacao : feitas) {
                Resposta resposta = efetuar(operacao);
                if (!resposta.sucesso()) {
                    throw new IllegalStateException("Migração falhou: " + resposta.resultado());
                }
                ids.add(resposta.id());
            }
            velho.substituidaPor = nova;
            mercado.migrar(antiga, nova);
            novo.saldoInicial = velho.saldoInicial;
            velho.saldoInicial = 0;
            // O que já foi sacado hoje continua contando no limite da conta nova.
            Long sacadoHoje = sacado.remove(new SaqueDeHoje(relogio.dia(), antiga));
            if (sacadoHoje != null) {
                sacado.merge(new SaqueDeHoje(relogio.dia(), nova), sacadoHoje, Math::addExact);
            }
            for (Guardada guardada : cobrancas.values()) {
                if (guardada.situacao == SituacaoCobranca.PENDENTE
                        && (antiga.equals(guardada.cobranca.pagador())
                        || antiga.equals(guardada.cobranca.recebedor()))) {
                    guardada.situacao = SituacaoCobranca.CANCELADA;
                }
            }
            modificacoes++;
        }
        for (int i = 0; i < feitas.size(); i++) {
            avisar(feitas.get(i), ids.get(i));
        }
        return Resposta.ok(nova.uuid());
    }

    /** Com quanto a conta nova ficaria depois de {@link #migrar}. */
    public synchronized OptionalLong previaDeMigracao(IdConta antiga, IdConta nova) {
        if (!ativa(antiga) || !livro.existe(nova) || antiga.equals(nova)) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(livro.saldo(antiga) + livro.saldo(nova) - aDevolver(antiga, nova));
    }

    public synchronized boolean ehTeste(IdConta conta) {
        Cadastro cadastro = cadastros.get(conta);
        return cadastro != null && cadastro.teste;
    }

    private long aDevolver(IdConta antiga, IdConta nova) {
        return Math.min(cadastros.get(nova).saldoInicial,
                Math.addExact(livro.saldo(antiga), livro.saldo(nova)));
    }

    public synchronized boolean existe(IdConta conta) {
        return ativa(conta);
    }

    public synchronized OptionalLong saldo(IdConta conta) {
        return ativa(conta) ? OptionalLong.of(livro.saldo(conta)) : OptionalLong.empty();
    }

    /** Se várias contas usaram o nome, vale a de jogador real vista por último. */
    public synchronized Optional<IdConta> procurarPorNome(String nome) {
        IdConta achada = null;
        boolean achadaEhTeste = true;
        for (Map.Entry<IdConta, Cadastro> entrada : cadastros.entrySet()) {
            Cadastro cadastro = entrada.getValue();
            if (cadastro.substituidaPor == null && cadastro.nome != null
                    && cadastro.nome.equalsIgnoreCase(nome)
                    && (achada == null || achadaEhTeste || !cadastro.teste)) {
                achada = entrada.getKey();
                achadaEhTeste = cadastro.teste;
            }
        }
        return Optional.ofNullable(achada);
    }

    /** Uma conta já migrada com este nome, para o caso de o jogador voltar a usá-lo. */
    public synchronized Optional<IdConta> procurarEncerradaPorNome(String nome) {
        return cadastros.entrySet().stream()
                .filter(e -> e.getValue().substituidaPor != null
                        && e.getValue().nome != null
                        && e.getValue().nome.equalsIgnoreCase(nome))
                .map(Map.Entry::getKey)
                .findFirst();
    }

    /** Nomes das contas que valem, para sugerir nos comandos. */
    public synchronized List<String> nomes() {
        return cadastros.values().stream()
                .filter(c -> c.substituidaPor == null && c.nome != null)
                .map(c -> c.nome)
                .distinct()
                .toList();
    }

    public synchronized Optional<String> nomeDe(IdConta conta) {
        Cadastro cadastro = cadastros.get(conta);
        return cadastro == null ? Optional.empty() : Optional.ofNullable(cadastro.nome);
    }

    /** As contas de jogadores que valem, em ordem alfabética, para as listas na tela. */
    public synchronized List<ContaNomeada> contasAtivas() {
        return cadastros.entrySet().stream()
                .filter(e -> e.getValue().substituidaPor == null && e.getValue().nome != null)
                .map(e -> new ContaNomeada(e.getKey(), e.getValue().nome, e.getValue().teste))
                .sorted(Comparator.comparing(ContaNomeada::nome, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(c -> c.conta().uuid()))
                .toList();
    }

    /** O dia de Minecraft em que uma cobrança deixa de valer. */
    public synchronized OptionalLong venceNoDia(UUID cobranca) {
        Guardada guardada = cobrancas.get(cobranca);
        return guardada == null ? OptionalLong.empty()
                : OptionalLong.of(guardada.diaCriada + regras.validadeCobrancaEmDias());
    }

    public synchronized int numeroDeContas() {
        return (int) cadastros.values().stream().filter(c -> c.substituidaPor == null).count();
    }

    // ----- Operações dos mods e dos jogadores -----

    public Resposta cobrar(Cobranca cobranca) {
        Resultado erro = validar(cobranca);
        if (erro != null) {
            return Resposta.falha(erro);
        }
        Operacao operacao = operacaoDa(cobranca);
        return atender(cobranca.pedido(), assinatura("cobrar", cobranca), operacao,
                () -> efetuar(operacao));
    }

    public Resposta transferir(Transferencia t) {
        if (t == null || !pedidoValido(t.pedido()) || !contaValida(t.origem())
                || !contaValida(t.destino()) || t.origem().equals(t.destino())
                || !textoValido(t.motivo())) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        if (!valorValido(t.valor())) {
            return Resposta.falha(Resultado.VALOR_INVALIDO);
        }
        Operacao operacao = new Operacao(TipoMovimento.TRANSFERENCIA, t.pedido().modId(),
                t.origem(), t.destino(), t.valor(), t.motivo());
        return atender(t.pedido(),
                assinatura("transferir", t.origem(), t.destino(), t.valor(), t.motivo()), operacao,
                () -> efetuar(operacao));
    }

    public Resposta creditar(Credito credito) {
        if (credito == null || !pedidoValido(credito.pedido()) || !contaValida(credito.destino())
                || !textoValido(credito.motivo())) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        if (!valorValido(credito.valor())) {
            return Resposta.falha(Resultado.VALOR_INVALIDO);
        }
        String modId = credito.pedido().modId();
        Operacao operacao = new Operacao(TipoMovimento.CREDITO, modId, IdConta.EMISSAO,
                credito.destino(), credito.valor(), credito.motivo());
        String assinatura = assinatura("creditar", credito.destino(), credito.valor(), credito.motivo());
        return atender(credito.pedido(), assinatura, operacao, () -> {
            CreditoDoDia chave = new CreditoDoDia(relogio.dia(), modId);
            long usado = creditado.getOrDefault(chave, 0L);
            if (credito.valor() > regras.limiteCreditoDiarioPorMod() - usado) {
                return Resposta.falha(Resultado.LIMITE_EXCEDIDO);
            }
            Resposta resposta = efetuar(operacao);
            if (resposta.sucesso()) {
                creditado.put(chave, usado + credito.valor());
            }
            return resposta;
        });
    }

    public Resposta estornar(Estorno estorno) {
        if (estorno == null || !pedidoValido(estorno.pedido()) || estorno.transacao() == null
                || !textoValido(estorno.motivo())) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        if (!valorValido(estorno.valor())) {
            return Resposta.falha(Resultado.VALOR_INVALIDO);
        }
        String modId = estorno.pedido().modId();
        Transacao original;
        synchronized (this) {
            original = livro.transacao(estorno.transacao());
        }
        String conteudo = assinatura("estornar", estorno.transacao(), estorno.valor(),
                estorno.motivo());
        if (original == null || original.tipo() != TipoMovimento.COBRANCA) {
            return atender(estorno.pedido(), conteudo, null,
                    () -> Resposta.falha(Resultado.NAO_ENCONTRADA));
        }
        if (!original.autor().equals(modId)) {
            return atender(estorno.pedido(), conteudo, null,
                    () -> Resposta.falha(Resultado.SEM_PERMISSAO));
        }
        // Se a conta foi migrada, o dinheiro sai e volta pela conta nova.
        Operacao operacao;
        synchronized (this) {
            operacao = new Operacao(TipoMovimento.ESTORNO, modId, atual(original.para()),
                    atual(original.de()), estorno.valor(), estorno.motivo());
        }
        return atender(estorno.pedido(), conteudo, operacao, () -> {
            long jaDevolvido = estornado.getOrDefault(original.id(), 0L);
            if (estorno.valor() > original.valor() - jaDevolvido) {
                return Resposta.falha(Resultado.LIMITE_EXCEDIDO);
            }
            Resposta resposta = efetuar(operacao);
            if (resposta.sucesso()) {
                estornado.put(original.id(), jaDevolvido + estorno.valor());
            }
            return resposta;
        });
    }

    public Resposta registrarVenda(Venda venda) {
        if (venda == null || !pedidoValido(venda.pedido()) || !contaValida(venda.comprador())
                || (venda.vendedor() != null && !contaValida(venda.vendedor()))
                || !textoValido(venda.categoria())) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        if (!valorValido(venda.valor())) {
            return Resposta.falha(Resultado.VALOR_INVALIDO);
        }
        String assinatura = assinatura("venda", venda.comprador(), venda.vendedor(),
                venda.valor(), venda.categoria());
        return atender(venda.pedido(), assinatura, null, () -> {
            if (!ativa(venda.comprador())
                    || (venda.vendedor() != null && !ativa(venda.vendedor()))) {
                return Resposta.falha(Resultado.CONTA_INEXISTENTE);
            }
            diaDeHoje().vendas += venda.valor();
            return Resposta.ok(UUID.randomUUID());
        });
    }

    // ----- Notas -----

    /** A resposta de um saque e as notas a entregar; sem notas se falhou ou é repetido. */
    public record Saque(Resposta resposta, List<Cedulas.Maco> notas) {
    }

    /** A resposta de um depósito, o que foi aceito e o total em centavos. */
    public record Deposito(Resposta resposta, List<Cedulas.Maco> aceitas, long total) {
    }

    /**
     * Tira do saldo um valor inteiro em K$ e cria uma série com o menor número de notas.
     * Quem chama entrega as notas devolvidas. Repetir o pedido não entrega outra vez.
     */
    public Saque sacar(Pedido pedido, IdConta conta, long valor) {
        if (!pedidoValido(pedido) || !contaValida(conta)) {
            return new Saque(Resposta.falha(Resultado.PEDIDO_INVALIDO), List.of());
        }
        if (!valorValido(valor) || valor % 100 != 0) {
            return new Saque(Resposta.falha(Resultado.VALOR_INVALIDO), List.of());
        }
        synchronized (this) {
            // Recusas comuns não são guardadas, para o arquivo não crescer à toa.
            if (!atendidos.containsKey(pedido) && !bloqueada) {
                if (!ativa(conta)) {
                    return new Saque(Resposta.falha(Resultado.CONTA_INEXISTENTE), List.of());
                }
                if (valor > disponivelParaSaque(conta)) {
                    return new Saque(Resposta.falha(Resultado.LIMITE_EXCEDIDO), List.of());
                }
                if (livro.saldo(conta) < valor) {
                    return new Saque(Resposta.falha(Resultado.SALDO_INSUFICIENTE), List.of());
                }
            }
        }
        Operacao operacao = new Operacao(TipoMovimento.SAQUE, "kscash", conta, IdConta.NOTAS,
                valor, "Saque no caixa eletrônico");
        List<Cedulas.Maco> entregar = new ArrayList<>();
        Resposta resposta = atender(pedido, assinatura("sacar", conta, valor), operacao, () -> {
            if (valor > disponivelParaSaque(conta)) {
                return Resposta.falha(Resultado.LIMITE_EXCEDIDO);
            }
            Resposta feita = efetuar(operacao);
            if (feita.sucesso()) {
                int[] quantidades = Cedulas.distribuir(valor / 100);
                series.put(feita.id(), new Serie(conta, relogio.dia(), quantidades));
                sacado.merge(new SaqueDeHoje(relogio.dia(), conta), valor, Math::addExact);
                entregar.addAll(Cedulas.macos(feita.id(), quantidades));
            }
            return feita;
        });
        return new Saque(resposta, List.copyOf(entregar));
    }

    /**
     * Transforma notas em saldo. De cada série só é aceito o que o banco ainda espera
     * receber, então cópias e notas inventadas não valem nada. Quem chama já deve ter
     * tirado as notas do jogador e devolve as que não forem aceitas.
     */
    public Deposito depositar(Pedido pedido, IdConta conta, List<Cedulas.Maco> notas) {
        if (!pedidoValido(pedido) || !contaValida(conta) || notas == null || notas.isEmpty()
                || notas.stream().anyMatch(m -> m == null || m.serie() == null
                || !Cedulas.VALORES.contains(m.valor()) || m.quantidade() <= 0)) {
            return new Deposito(Resposta.falha(Resultado.PEDIDO_INVALIDO), List.of(), 0);
        }
        long previsto;
        synchronized (this) {
            previsto = totalDe(aceitaveis(notas));
            if (!atendidos.containsKey(pedido) && !bloqueada) {
                if (!ativa(conta)) {
                    return new Deposito(Resposta.falha(Resultado.CONTA_INEXISTENTE), List.of(), 0);
                }
                if (previsto == 0) {
                    return new Deposito(Resposta.falha(Resultado.NAO_ENCONTRADA), List.of(), 0);
                }
            }
        }
        Operacao operacao = previsto == 0 ? null : new Operacao(TipoMovimento.DEPOSITO, "kscash",
                IdConta.NOTAS, conta, previsto, "Depósito no caixa eletrônico");
        StringBuilder conteudo = new StringBuilder(assinatura("depositar", conta));
        notas.forEach(m -> conteudo.append(assinatura("", m.serie(), m.valor(), m.quantidade())));
        List<Cedulas.Maco> aceitas = new ArrayList<>();
        Resposta resposta = atender(pedido, conteudo.toString(), operacao, () -> {
            List<Cedulas.Maco> agora = aceitaveis(notas);
            if (operacao == null || totalDe(agora) != operacao.valor()) {
                // As séries mudaram enquanto os outros mods eram avisados.
                return Resposta.falha(Resultado.CANCELADA);
            }
            Resposta feita = efetuar(operacao);
            if (feita.sucesso()) {
                agora.forEach(this::baixar);
                aceitas.addAll(agora);
            }
            return feita;
        });
        return new Deposito(resposta, List.copyOf(aceitas), totalDe(aceitas));
    }

    /** Quantas notas deste valor o banco ainda espera receber desta série. */
    public synchronized int restantes(UUID serie, int valor) {
        Serie emitida = series.get(serie);
        int indice = Cedulas.VALORES.indexOf(valor);
        return emitida == null || indice < 0 ? 0 : emitida.restam[indice];
    }

    /** Quanto a conta ainda pode sacar hoje, em centavos. */
    public synchronized long disponivelParaSaque(IdConta conta) {
        return Math.max(0, regras.limiteSaqueDiario()
                - sacado.getOrDefault(new SaqueDeHoje(relogio.dia(), conta), 0L));
    }

    /** Junta os maços repetidos e corta o que passa do que cada série ainda espera. */
    private List<Cedulas.Maco> aceitaveis(List<Cedulas.Maco> notas) {
        Map<UUID, long[]> pedidas = new LinkedHashMap<>();
        for (Cedulas.Maco maco : notas) {
            pedidas.computeIfAbsent(maco.serie(), s -> new long[Cedulas.VALORES.size()])
                    [Cedulas.VALORES.indexOf(maco.valor())] += maco.quantidade();
        }
        List<Cedulas.Maco> aceitas = new ArrayList<>();
        pedidas.forEach((id, quantidades) -> {
            Serie serie = series.get(id);
            if (serie == null) {
                return;
            }
            for (int i = 0; i < quantidades.length; i++) {
                int aceita = (int) Math.min(quantidades[i], serie.restam[i]);
                if (aceita > 0) {
                    aceitas.add(new Cedulas.Maco(id, Cedulas.VALORES.get(i), aceita));
                }
            }
        });
        return aceitas;
    }

    private void baixar(Cedulas.Maco maco) {
        Serie serie = series.get(maco.serie());
        serie.restam[Cedulas.VALORES.indexOf(maco.valor())] -= maco.quantidade();
        if (serie.vazia()) {
            series.remove(maco.serie());
        }
    }

    private static long totalDe(List<Cedulas.Maco> notas) {
        return notas.stream().mapToLong(m -> 100L * m.valor() * m.quantidade()).sum();
    }

    // ----- Bolsa -----

    /**
     * Compra ações ao preço do momento, mais a corretagem.
     *
     * @param maximo o maior total que quem pediu aceita pagar; acima dele nada é feito
     */
    public Resposta comprarAcoes(Pedido pedido, IdConta conta, String empresa, int quantidade,
                                 long maximo) {
        if (!pedidoValido(pedido) || !contaValida(conta) || empresa == null) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        if (quantidade <= 0 || quantidade > Mercado.MAXIMO_POR_ORDEM) {
            return Resposta.falha(Resultado.VALOR_INVALIDO);
        }
        long previsto;
        synchronized (this) {
            // Recusas comuns não são guardadas, para o arquivo não crescer à toa.
            if (!atendidos.containsKey(pedido) && !bloqueada) {
                Resultado recusa = recusaDeCompra(conta, empresa, quantidade, maximo);
                if (recusa != null) {
                    return Resposta.falha(recusa);
                }
            }
            previsto = mercado.existe(empresa) ? mercado.custoDeCompra(empresa, quantidade) : 0;
        }
        Operacao operacao = previsto <= 0 ? null : new Operacao(TipoMovimento.COMPRA_DE_ACOES,
                "kscash", conta, IdConta.INVESTIMENTOS, previsto,
                "Compra: " + quantidade + " " + empresa);
        Operacao[] corretagem = {null};
        UUID[] codigo = {null};
        Resposta resposta = atender(pedido,
                assinatura("comprarAcoes", conta, empresa, quantidade, maximo), operacao, () -> {
                    Resultado recusa = recusaDeCompra(conta, empresa, quantidade, maximo);
                    if (recusa != null) {
                        return Resposta.falha(recusa);
                    }
                    if (operacao == null
                            || mercado.custoDeCompra(empresa, quantidade) != operacao.valor()) {
                        return Resposta.falha(Resultado.PRECO_MUDOU);
                    }
                    long taxa = Mercado.taxa(operacao.valor(), mercado.corretagem());
                    Resposta feita = obrigatorio(operacao);
                    if (taxa > 0) {
                        corretagem[0] = corretagem(conta, taxa, empresa);
                        codigo[0] = obrigatorio(corretagem[0]).id();
                    }
                    mercado.comprar(conta, empresa, quantidade, operacao.valor(), taxa,
                            relogio.tick());
                    return feita;
                });
        if (codigo[0] != null) {
            avisar(corretagem[0], codigo[0]);
        }
        return resposta;
    }

    /**
     * Vende ações ao preço do momento; a corretagem sai do que for recebido.
     *
     * @param minimo o menor valor líquido que quem pediu aceita receber
     */
    public Resposta venderAcoes(Pedido pedido, IdConta conta, String empresa, int quantidade,
                                long minimo) {
        if (!pedidoValido(pedido) || !contaValida(conta) || empresa == null) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        if (quantidade <= 0 || quantidade > Mercado.MAXIMO_POR_ORDEM) {
            return Resposta.falha(Resultado.VALOR_INVALIDO);
        }
        long previsto;
        synchronized (this) {
            if (!atendidos.containsKey(pedido) && !bloqueada) {
                Resultado recusa = recusaDeVenda(conta, empresa, quantidade, minimo);
                if (recusa != null) {
                    return Resposta.falha(recusa);
                }
            }
            previsto = mercado.posicao(conta, empresa).quantidade() >= quantidade
                    ? mercado.valorDeVenda(empresa, quantidade) : 0;
        }
        Operacao operacao = previsto <= 0 ? null : new Operacao(TipoMovimento.VENDA_DE_ACOES,
                "kscash", IdConta.INVESTIMENTOS, conta, previsto,
                "Venda: " + quantidade + " " + empresa);
        Operacao[] corretagem = {null};
        UUID[] codigo = {null};
        Resposta resposta = atender(pedido,
                assinatura("venderAcoes", conta, empresa, quantidade, minimo), operacao, () -> {
                    Resultado recusa = recusaDeVenda(conta, empresa, quantidade, minimo);
                    if (recusa != null) {
                        return Resposta.falha(recusa);
                    }
                    if (operacao == null
                            || mercado.valorDeVenda(empresa, quantidade) != operacao.valor()) {
                        return Resposta.falha(Resultado.PRECO_MUDOU);
                    }
                    Mercado.Posicao parte = mercado.parte(conta, empresa, quantidade);
                    long taxa = Mercado.taxa(operacao.valor(), mercado.corretagem());
                    // O lucro é dinheiro novo e o prejuízo sai de circulação; a conta de
                    // investimentos fica sempre igual ao que ainda está investido.
                    long ganho = operacao.valor() - parte.custo();
                    if (ganho != 0) {
                        obrigatorio(new Operacao(TipoMovimento.RESULTADO_DE_ACOES, "kscash",
                                ganho > 0 ? IdConta.EMISSAO : IdConta.INVESTIMENTOS,
                                ganho > 0 ? IdConta.INVESTIMENTOS : IdConta.EMISSAO,
                                Math.abs(ganho), operacao.motivo()));
                    }
                    Resposta feita = obrigatorio(operacao);
                    if (taxa > 0) {
                        corretagem[0] = corretagem(conta, taxa, empresa);
                        codigo[0] = obrigatorio(corretagem[0]).id();
                    }
                    mercado.vender(conta, empresa, parte, operacao.valor(), taxa, relogio.tick());
                    return feita;
                });
        if (codigo[0] != null) {
            avisar(corretagem[0], codigo[0]);
        }
        return resposta;
    }

    private Resultado recusaDeCompra(IdConta conta, String empresa, int quantidade, long maximo) {
        if (!ativa(conta)) {
            return Resultado.CONTA_INEXISTENTE;
        }
        if (mercado.pausada() || !mercado.negociavel(empresa)) {
            return Resultado.BOLSA_FECHADA;
        }
        if (mercado.emitidas(empresa) + quantidade > Mercado.MAXIMO_EMITIDAS) {
            return Resultado.LIMITE_EXCEDIDO;
        }
        long custo = mercado.custoDeCompra(empresa, quantidade);
        long total = custo + Mercado.taxa(custo, mercado.corretagem());
        if (total > maximo) {
            return Resultado.PRECO_MUDOU;
        }
        return livro.saldo(conta) < total ? Resultado.SALDO_INSUFICIENTE : null;
    }

    private Resultado recusaDeVenda(IdConta conta, String empresa, int quantidade, long minimo) {
        if (!ativa(conta)) {
            return Resultado.CONTA_INEXISTENTE;
        }
        if (mercado.pausada() || !mercado.existe(empresa)) {
            return Resultado.BOLSA_FECHADA;
        }
        if (mercado.posicao(conta, empresa).quantidade() < quantidade) {
            return Resultado.SEM_ACOES;
        }
        long valor = mercado.valorDeVenda(empresa, quantidade);
        return valor - Mercado.taxa(valor, mercado.corretagem()) < minimo
                ? Resultado.PRECO_MUDOU : null;
    }

    private static Operacao corretagem(IdConta conta, long taxa, String empresa) {
        return new Operacao(TipoMovimento.CORRETAGEM, "kscash", conta, IdConta.EMISSAO, taxa,
                "Corretagem: " + empresa);
    }

    /** Para os passos de uma operação já conferida: falhar aqui seria um defeito. */
    private Resposta obrigatorio(Operacao operacao) {
        Resposta resposta = efetuar(operacao);
        if (!resposta.sucesso()) {
            bloquear("uma operação da bolsa ficou pela metade");
            throw new IllegalStateException("Operação da bolsa falhou: " + resposta.resultado());
        }
        return resposta;
    }

    /** Um passo dos preços. Com a economia bloqueada, nada muda. */
    public synchronized Optional<Mercado.Noticia> atualizarMercado() {
        if (bloqueada || mercado.pausada()) {
            return Optional.empty();
        }
        modificacoes++;
        return Optional.ofNullable(mercado.atualizar(relogio.tick()));
    }

    public synchronized boolean mercadoPausado() {
        return mercado.pausada();
    }

    /** Por um administrador: fecha ou reabre a bolsa. */
    public synchronized boolean pausarMercado(boolean pausar) {
        if (bloqueada || mercado.pausada() == pausar) {
            return false;
        }
        mercado.pausar(pausar);
        modificacoes++;
        return true;
    }

    /** Por um administrador: faz sair uma notícia boa ou ruim de uma empresa. */
    public synchronized boolean noticiaNoMercado(String empresa, boolean alta) {
        if (bloqueada || mercado.noticiar(empresa, alta, relogio.tick()) == null) {
            return false;
        }
        modificacoes++;
        return true;
    }

    /** Preços, carteira e histórico, como a conta os vê. */
    public synchronized Mercado.Painel painelDaBolsa(IdConta conta) {
        return mercado.painel(conta);
    }

    // ----- Cobranças à distância -----

    public Resposta criarCobranca(Cobranca cobranca) {
        Resultado erro = validar(cobranca);
        if (erro != null) {
            return Resposta.falha(erro);
        }
        boolean[] nova = {false};
        Resposta criada = atender(cobranca.pedido(), assinatura("criarCobranca", cobranca), null, () -> {
            if (!ativa(cobranca.pagador())
                    || (cobranca.recebedor() != null && !ativa(cobranca.recebedor()))) {
                return Resposta.falha(Resultado.CONTA_INEXISTENTE);
            }
            if (cobrancasPendentes(cobranca.pagador()).size() >= regras.maximoCobrancasPendentes()) {
                return Resposta.falha(Resultado.LIMITE_EXCEDIDO);
            }
            UUID id = UUID.randomUUID();
            cobrancas.put(id, new Guardada(cobranca, relogio.dia()));
            nova[0] = true;
            return Resposta.ok(id);
        });
        if (nova[0]) {
            try {
                vigia.cobrancaCriada(cobranca);
            } catch (RuntimeException falha) {
                LOG.log(System.Logger.Level.ERROR, "Falha no aviso de cobrança criada", falha);
            }
        }
        return criada;
    }

    /** O próprio pagador aprova; se faltar saldo, a cobrança continua pendente. */
    public Resposta aprovarCobranca(IdConta pagador, UUID id) {
        Guardada guardada;
        Operacao operacao;
        synchronized (this) {
            guardada = cobrancas.get(id);
            Resposta impedimento = impedimento(guardada, pagador);
            if (impedimento != null) {
                return impedimento;
            }
            operacao = operacaoDa(guardada.cobranca);
        }
        if (!vigia.permitir(operacao)) {
            return Resposta.falha(Resultado.CANCELADA);
        }
        Resposta resposta;
        synchronized (this) {
            Resposta impedimento = impedimento(guardada, pagador);
            if (impedimento != null) {
                return impedimento;
            }
            resposta = efetuar(operacao);
            if (resposta.sucesso()) {
                modificacoes++;
                guardada.situacao = SituacaoCobranca.PAGA;
                guardada.transacao = resposta.id();
            }
        }
        if (resposta.sucesso()) {
            avisar(operacao, resposta.id());
        }
        return resposta;
    }

    public synchronized Resposta recusarCobranca(IdConta pagador, UUID id) {
        Guardada guardada = cobrancas.get(id);
        if (guardada == null) {
            return Resposta.falha(Resultado.NAO_ENCONTRADA);
        }
        if (!guardada.cobranca.pagador().equals(pagador)) {
            return Resposta.falha(Resultado.SEM_PERMISSAO);
        }
        return encerrar(id, guardada, SituacaoCobranca.RECUSADA);
    }

    public synchronized Resposta cancelarCobranca(String modId, UUID id) {
        Guardada guardada = cobrancas.get(id);
        if (guardada == null) {
            return Resposta.falha(Resultado.NAO_ENCONTRADA);
        }
        if (!guardada.cobranca.pedido().modId().equals(modId)) {
            return Resposta.falha(Resultado.SEM_PERMISSAO);
        }
        return encerrar(id, guardada, SituacaoCobranca.CANCELADA);
    }

    public synchronized Optional<EstadoCobranca> consultarCobranca(String modId, UUID id) {
        Guardada guardada = cobrancas.get(id);
        if (guardada == null || !guardada.cobranca.pedido().modId().equals(modId)) {
            return Optional.empty();
        }
        expirarSeVenceu(guardada);
        return Optional.of(guardada.estado(id));
    }

    public synchronized List<EstadoCobranca> cobrancasPendentes(IdConta pagador) {
        List<EstadoCobranca> pendentes = new ArrayList<>();
        cobrancas.forEach((id, guardada) -> {
            expirarSeVenceu(guardada);
            if (guardada.situacao == SituacaoCobranca.PENDENTE
                    && guardada.cobranca.pagador().equals(pagador)) {
                pendentes.add(guardada.estado(id));
            }
        });
        return pendentes;
    }

    // ----- Administração -----

    /** Cria (valor positivo) ou retira (negativo) dinheiro por comando de administrador. */
    public Resposta ajustar(IdConta conta, long valor, String administrador, String motivo) {
        if (!contaValida(conta) || administrador == null || administrador.isBlank()
                || !textoValido(motivo)) {
            return Resposta.falha(Resultado.PEDIDO_INVALIDO);
        }
        if (valor == 0 || valor > regras.valorMaximoPorOperacao()
                || valor < -regras.valorMaximoPorOperacao()) {
            return Resposta.falha(Resultado.VALOR_INVALIDO);
        }
        Operacao operacao = new Operacao(TipoMovimento.AJUSTE_ADMINISTRATIVO,
                "admin:" + administrador,
                valor > 0 ? IdConta.EMISSAO : conta,
                valor > 0 ? conta : IdConta.EMISSAO,
                Math.abs(valor), motivo);
        Resposta resposta;
        synchronized (this) {
            if (bloqueada) {
                return Resposta.falha(Resultado.BLOQUEADO);
            }
            resposta = efetuar(operacao);
        }
        if (resposta.sucesso()) {
            avisar(operacao, resposta.id());
        }
        return resposta;
    }

    /** Confere as contas. Se não fecharem, bloqueia novas operações e devolve false. */
    public synchronized boolean conferir() {
        if (!bloqueada && !livro.integro()) {
            bloquear("as contas não fecham");
        }
        if (!bloqueada && livro.saldo(IdConta.NOTAS)
                != series.values().stream().mapToLong(Serie::valor).sum()) {
            bloquear("as notas em circulação não batem com as séries");
        }
        if (!bloqueada && livro.saldo(IdConta.INVESTIMENTOS) != mercado.investido()) {
            bloquear("o dinheiro investido não bate com as carteiras");
        }
        return !bloqueada;
    }

    /** Para de movimentar dinheiro até os dados serem restaurados. */
    public synchronized void bloquear(String motivo) {
        bloqueada = true;
        motivoDoBloqueio = motivo;
        LOG.log(System.Logger.Level.ERROR, "KScash bloqueado: " + motivo);
    }

    public synchronized Optional<String> motivoDoBloqueio() {
        return bloqueada ? Optional.of(motivoDoBloqueio) : Optional.empty();
    }

    // ----- Gravação -----

    /** Aumenta a cada mudança; serve para saber se é preciso gravar. */
    public synchronized long modificacoes() {
        return modificacoes;
    }

    /** As transações feitas desde a última chamada, para o histórico completo. */
    public synchronized List<Transacao> drenarNovas() {
        List<Transacao> drenadas = new ArrayList<>(novas);
        novas.clear();
        return drenadas;
    }

    /** Esquece registros antigos, para o arquivo não crescer sem fim. Saldos não mudam. */
    public synchronized void podar() {
        long limite = relogio.dia() - DIAS_DE_RETENCAO;
        atendidos.values().removeIf(a -> a.dia() < limite);
        cobrancas.values().forEach(this::expirarSeVenceu);
        cobrancas.values().removeIf(c -> c.situacao != SituacaoCobranca.PENDENTE
                && c.diaCriada < limite);
        creditado.keySet().removeIf(c -> c.dia() < relogio.dia());
        sacado.keySet().removeIf(c -> c.dia() < relogio.dia());
        livro.podar(MOVIMENTOS_POR_CONTA, t -> t.tipo() == TipoMovimento.COBRANCA
                && t.tick() / Relogio.TICKS_POR_DIA >= limite);
        estornado.keySet().removeIf(id -> livro.transacao(id) == null);
    }

    public synchronized Estado exportar() {
        List<Estado.Conta> contas = new ArrayList<>();
        livro.saldos().forEach((id, saldo) -> {
            if (id.doSistema()) {
                contas.add(new Estado.Conta(id, saldo, null, false, null, 0));
            }
        });
        cadastros.forEach((id, c) -> contas.add(new Estado.Conta(id, livro.saldo(id), c.nome,
                c.teste, c.substituidaPor, c.saldoInicial)));
        List<Estado.PedidoFeito> pedidos = atendidos.entrySet().stream()
                .map(e -> new Estado.PedidoFeito(e.getKey(), e.getValue().assinatura(),
                        e.getValue().resposta(), e.getValue().dia()))
                .toList();
        List<Estado.CobrancaFeita> feitas = cobrancas.entrySet().stream()
                .map(e -> new Estado.CobrancaFeita(e.getKey(), e.getValue().cobranca,
                        e.getValue().diaCriada, e.getValue().situacao, e.getValue().transacao))
                .toList();
        List<Estado.CreditoFeito> creditos = creditado.entrySet().stream()
                .map(e -> new Estado.CreditoFeito(e.getKey().dia(), e.getKey().modId(),
                        e.getValue()))
                .toList();
        List<Estado.ResumoDoDia> resumos = dias.entrySet().stream()
                .map(e -> new Estado.ResumoDoDia(e.getKey(), e.getValue().criado,
                        e.getValue().removido, e.getValue().vendas, e.getValue().saldoInicial))
                .toList();
        List<Estado.SerieDeCedulas> emitidas = series.entrySet().stream()
                .map(e -> new Estado.SerieDeCedulas(e.getKey(), e.getValue().conta,
                        e.getValue().dia, e.getValue().restam[0], e.getValue().restam[1],
                        e.getValue().restam[2], e.getValue().restam[3]))
                .toList();
        List<Estado.SaqueDoDia> saques = sacado.entrySet().stream()
                .map(e -> new Estado.SaqueDoDia(e.getKey().dia(), e.getKey().conta(),
                        e.getValue()))
                .toList();
        return new Estado(contas, livro.todas(), pedidos, feitas, new HashMap<>(estornado),
                creditos, resumos, proximoNumero, emitidas, saques, mercado.exportar());
    }

    /**
     * Substitui tudo pelos dados gravados e desfaz o bloqueio.
     *
     * @throws IllegalArgumentException se os dados estiverem incompletos ou não fecharem;
     *                                  nesse caso nada muda
     */
    public synchronized void restaurar(Estado estado) {
        conferirEstado(estado);
        livro.limpar();
        cadastros.clear();
        atendidos.clear();
        cobrancas.clear();
        estornado.clear();
        creditado.clear();
        dias.clear();
        series.clear();
        sacado.clear();
        novas.clear();
        mercado.restaurar(estado.bolsa());
        for (Estado.Conta c : estado.contas()) {
            livro.restaurarSaldo(c.id(), c.saldo());
            if (!c.id().doSistema()) {
                Cadastro cadastro = new Cadastro();
                cadastro.nome = c.nome();
                cadastro.teste = c.teste();
                cadastro.substituidaPor = c.substituidaPor();
                cadastro.saldoInicial = c.saldoInicial();
                cadastros.put(c.id(), cadastro);
            }
        }
        estado.transacoes().forEach(livro::recolocar);
        estado.pedidos().forEach(p -> atendidos.put(p.pedido(),
                new Atendido(p.assinatura(), p.resposta(), p.dia())));
        estado.cobrancas().forEach(c -> {
            Guardada guardada = new Guardada(c.cobranca(), c.diaCriada());
            guardada.situacao = c.situacao();
            guardada.transacao = c.transacao();
            cobrancas.put(c.id(), guardada);
        });
        estornado.putAll(estado.estornado());
        estado.series().forEach(e -> series.put(e.id(), new Serie(e.conta(), e.dia(),
                new int[]{e.de100(), e.de50(), e.de20(), e.de1()})));
        estado.saques().forEach(e ->
                sacado.put(new SaqueDeHoje(e.dia(), e.conta()), e.valor()));
        estado.creditado().forEach(c ->
                creditado.put(new CreditoDoDia(c.dia(), c.modId()), c.valor()));
        estado.dias().forEach(d -> {
            Dia dia = new Dia();
            dia.criado = d.criado();
            dia.removido = d.removido();
            dia.vendas = d.vendas();
            dia.saldoInicial = d.saldoInicial();
            dias.put(d.dia(), dia);
        });
        proximoNumero = estado.proximoNumero();
        bloqueada = false;
        motivoDoBloqueio = null;
        modificacoes++;
    }

    /** Recusa dados incompletos ou que não fecham, antes de usá-los. */
    public static void conferirEstado(Estado estado) {
        exigir(estado != null && estado.contas() != null && estado.transacoes() != null
                && estado.pedidos() != null && estado.cobrancas() != null
                && estado.estornado() != null && estado.creditado() != null
                && estado.dias() != null && estado.series() != null && estado.saques() != null
                && estado.bolsa() != null,
                "faltam partes");
        Map<IdConta, Estado.Conta> contas = new HashMap<>();
        long soma = 0;
        for (Estado.Conta c : estado.contas()) {
            exigir(c != null && c.id() != null && contas.put(c.id(), c) == null,
                    "conta vazia ou repetida");
            exigir(c.saldo() >= 0 || c.id().equals(IdConta.EMISSAO), "saldo negativo");
            soma = Math.addExact(soma, c.saldo());
        }
        exigir(soma == 0, "as contas não fecham");
        exigir(contas.containsKey(IdConta.EMISSAO) && contas.containsKey(IdConta.NOTAS)
                && contas.containsKey(IdConta.INVESTIMENTOS), "faltam contas do sistema");
        for (Estado.Conta c : estado.contas()) {
            exigir(c.substituidaPor() == null || contas.containsKey(c.substituidaPor()),
                    "migração para conta que não existe");
        }
        for (Transacao t : estado.transacoes()) {
            exigir(t != null && t.id() != null && t.tipo() != null && contas.containsKey(t.de())
                    && contas.containsKey(t.para()) && t.numero() < estado.proximoNumero(),
                    "transação incompleta");
        }
        exigir(estado.pedidos().stream().allMatch(p -> p != null && p.pedido() != null
                && p.assinatura() != null && p.resposta() != null), "pedido incompleto");
        exigir(estado.cobrancas().stream().allMatch(c -> c != null && c.id() != null
                && c.cobranca() != null && c.cobranca().pedido() != null
                && c.cobranca().pagador() != null && c.situacao() != null),
                "cobrança incompleta");
        Set<UUID> vistas = new HashSet<>();
        long emNotas = 0;
        for (Estado.SerieDeCedulas e : estado.series()) {
            exigir(e != null && e.id() != null && e.conta() != null && vistas.add(e.id())
                    && e.de100() >= 0 && e.de50() >= 0 && e.de20() >= 0 && e.de1() >= 0,
                    "série de notas incompleta ou repetida");
            emNotas = Math.addExact(emNotas,
                    100 * (100L * e.de100() + 50L * e.de50() + 20L * e.de20() + e.de1()));
        }
        exigir(contas.get(IdConta.NOTAS).saldo() == emNotas,
                "as notas em circulação não batem com as séries");
        exigir(estado.saques().stream().allMatch(e -> e != null && e.conta() != null
                && e.valor() >= 0), "saque incompleto");
        conferirBolsa(estado.bolsa(), contas);
    }

    private static void conferirBolsa(Estado.Bolsa bolsa, Map<IdConta, Estado.Conta> contas) {
        exigir(bolsa.titulos() != null && bolsa.acoes() != null && bolsa.negocios() != null
                && bolsa.noticias() != null, "bolsa incompleta");
        Set<String> empresas = new HashSet<>();
        exigir(bolsa.titulos().stream().allMatch(t -> t != null && t.empresa() != null
                && t.empresa().valida() && empresas.add(t.empresa().id())
                && t.base() > 0 && t.justo() > 0 && Double.isFinite(t.base())
                && Double.isFinite(t.justo()) && t.historico() != null
                && t.historico().stream().allMatch(p -> p != null && p > 0)),
                "preço da bolsa incompleto");
        long investido = 0;
        Map<String, Long> emitidas = new HashMap<>();
        Set<String> vistas = new HashSet<>();
        for (Estado.Acoes a : bolsa.acoes()) {
            exigir(a != null && a.conta() != null && contas.containsKey(a.conta())
                    && empresas.contains(a.empresa()) && a.quantidade() > 0
                    && a.quantidade() <= Mercado.MAXIMO_EMITIDAS && a.custo() >= 0
                    && a.taxas() >= 0 && vistas.add(a.conta() + " " + a.empresa()),
                    "carteira incompleta ou repetida");
            exigir(emitidas.merge(a.empresa(), (long) a.quantidade(), Long::sum)
                    <= Mercado.MAXIMO_EMITIDAS, "ações demais de uma empresa");
            investido = Math.addExact(investido, a.custo());
        }
        exigir(contas.get(IdConta.INVESTIMENTOS).saldo() == investido,
                "o dinheiro investido não bate com as carteiras");
        exigir(bolsa.negocios().stream().allMatch(n -> n != null && n.conta() != null
                && n.negocio() != null && n.negocio().empresa() != null), "negócio incompleto");
        exigir(bolsa.noticias().stream().allMatch(n -> n != null && n.empresa() != null),
                "notícia incompleta");
    }

    private static void exigir(boolean condicao, String problema) {
        if (!condicao) {
            throw new IllegalArgumentException(problema);
        }
    }

    // ----- Consultas -----

    /**
     * Os movimentos mais recentes primeiro. Depois de uma migração, inclui o extrato da
     * conta antiga.
     */
    public synchronized List<Movimento> historico(IdConta conta, int maximo) {
        if (conta == null || maximo <= 0) {
            return new ArrayList<>();
        }
        Set<IdConta> proprias = new HashSet<>();
        proprias.add(conta);
        cadastros.keySet().stream().filter(c -> atual(c).equals(conta)).forEach(proprias::add);
        Map<UUID, Transacao> juntas = new HashMap<>();
        for (IdConta propria : proprias) {
            for (Transacao t : livro.extrato(propria)) {
                juntas.put(t.id(), t);
            }
        }
        return juntas.values().stream()
                // A passagem entre contas do mesmo jogador não muda o total dele.
                .filter(t -> !(proprias.contains(t.de()) && proprias.contains(t.para())))
                .sorted(Comparator.comparingLong(Transacao::numero).reversed())
                .limit(maximo)
                .map(t -> {
                    boolean saiu = proprias.contains(t.de());
                    IdConta outra = saiu ? t.para() : t.de();
                    return new Movimento(t.id(), t.tipo(), t.tick(),
                            saiu ? -t.valor() : t.valor(),
                            outra.doSistema() ? null : outra, t.autor(), t.motivo());
                })
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public synchronized Indicadores indicadores(long dia) {
        Dia dados = dias.getOrDefault(dia, new Dia());
        return new Indicadores(dia, dados.criado, dados.removido, dados.vendas,
                dados.saldoInicial, -livro.saldo(IdConta.EMISSAO));
    }

    public Indicadores indicadoresDeHoje() {
        return indicadores(relogio.dia());
    }

    // ----- Interno -----

    LivroCaixa livro() {
        return livro;
    }

    /** Responde pedidos repetidos, consulta o vigia e executa a ação sob bloqueio. */
    private Resposta atender(Pedido pedido, String conteudo, Operacao operacao,
                             Supplier<Resposta> acao) {
        synchronized (this) {
            Resposta anterior = respostaAnterior(pedido, conteudo);
            if (anterior != null) {
                return anterior;
            }
            if (bloqueada) {
                return Resposta.falha(Resultado.BLOQUEADO);
            }
        }
        boolean permitida = operacao == null || vigia.permitir(operacao);
        Resposta resposta;
        synchronized (this) {
            // Confere de novo: o aviso "antes" pode ter repetido o mesmo pedido.
            Resposta anterior = respostaAnterior(pedido, conteudo);
            if (anterior != null) {
                return anterior;
            }
            resposta = permitida ? acao.get() : Resposta.falha(Resultado.CANCELADA);
            if (resposta.resultado() != Resultado.BLOQUEADO) {
                atendidos.put(pedido, new Atendido(conteudo, resposta, relogio.dia()));
                modificacoes++;
            }
        }
        if (operacao != null && resposta.sucesso()) {
            avisar(operacao, resposta.id());
        }
        return resposta;
    }

    /** Se este pedido já tem uma resposta guardada. */
    public synchronized boolean pedidoAtendido(Pedido pedido) {
        return atendidos.containsKey(pedido);
    }

    private Resposta respostaAnterior(Pedido pedido, String conteudo) {
        Atendido atendido = atendidos.get(pedido);
        if (atendido == null) {
            return null;
        }
        return atendido.assinatura().equals(conteudo)
                ? atendido.resposta()
                : Resposta.falha(Resultado.PEDIDO_CONFLITANTE);
    }

    /** Chamar somente sob bloqueio. */
    private Resposta efetuar(Operacao operacao) {
        if (bloqueada) {
            return Resposta.falha(Resultado.BLOQUEADO);
        }
        if (!ativa(operacao.origem()) || !ativa(operacao.destino())) {
            return Resposta.falha(Resultado.CONTA_INEXISTENTE);
        }
        Transacao t = new Transacao(proximoNumero, UUID.randomUUID(), operacao.tipo(),
                relogio.tick(), operacao.origem(), operacao.destino(), operacao.valor(),
                operacao.autor(), operacao.motivo());
        Resultado resultado = livro.registrar(t);
        if (resultado != Resultado.SUCESSO) {
            return Resposta.falha(resultado);
        }
        proximoNumero++;
        modificacoes++;
        novas.add(t);
        contabilizar(operacao);
        return Resposta.ok(t.id());
    }

    private void contabilizar(Operacao operacao) {
        Dia dia = diaDeHoje();
        long valor = operacao.valor();
        boolean saiuDaEmissao = IdConta.EMISSAO.equals(operacao.origem());
        if (operacao.tipo() == TipoMovimento.SALDO_INICIAL) {
            dia.saldoInicial += valor;
        } else if (operacao.tipo() == TipoMovimento.MIGRACAO) {
            // Devolver o saldo inicial desfaz a entrega: não é dinheiro removido da economia.
            if (IdConta.EMISSAO.equals(operacao.destino())) {
                dia.saldoInicial -= valor;
            }
        } else if (operacao.tipo() == TipoMovimento.ESTORNO && saiuDaEmissao) {
            dia.removido -= valor;
        } else if (saiuDaEmissao) {
            dia.criado += valor;
        } else if (IdConta.EMISSAO.equals(operacao.destino())) {
            dia.removido += valor;
        }
    }

    private void avisar(Operacao operacao, UUID transacao) {
        try {
            vigia.concluida(operacao, transacao);
        } catch (RuntimeException erro) {
            // O dinheiro já se moveu: quem pediu precisa receber a resposta mesmo assim.
            LOG.log(System.Logger.Level.ERROR, "Falha em um aviso depois da operação", erro);
        }
    }

    private Resposta impedimento(Guardada guardada, IdConta pagador) {
        if (guardada == null) {
            return Resposta.falha(Resultado.NAO_ENCONTRADA);
        }
        if (!guardada.cobranca.pagador().equals(pagador)) {
            return Resposta.falha(Resultado.SEM_PERMISSAO);
        }
        expirarSeVenceu(guardada);
        if (guardada.situacao == SituacaoCobranca.PAGA) {
            return Resposta.ok(guardada.transacao);
        }
        if (guardada.situacao != SituacaoCobranca.PENDENTE) {
            return Resposta.falha(Resultado.NAO_ENCONTRADA);
        }
        return bloqueada ? Resposta.falha(Resultado.BLOQUEADO) : null;
    }

    /** Recusa ou cancela. Repetir o mesmo encerramento também é sucesso. */
    private Resposta encerrar(UUID id, Guardada guardada, SituacaoCobranca situacao) {
        expirarSeVenceu(guardada);
        if (guardada.situacao == SituacaoCobranca.PENDENTE) {
            guardada.situacao = situacao;
            modificacoes++;
        }
        return guardada.situacao == situacao
                ? Resposta.ok(id)
                : Resposta.falha(Resultado.NAO_ENCONTRADA);
    }

    private void expirarSeVenceu(Guardada guardada) {
        if (guardada.situacao == SituacaoCobranca.PENDENTE
                && relogio.dia() - guardada.diaCriada >= regras.validadeCobrancaEmDias()) {
            guardada.situacao = SituacaoCobranca.EXPIRADA;
        }
    }

    /** Conta que vale: existe e não foi substituída por uma migração. */
    private boolean ativa(IdConta conta) {
        if (conta == null || !livro.existe(conta)) {
            return false;
        }
        Cadastro cadastro = cadastros.get(conta);
        return cadastro == null || cadastro.substituidaPor == null;
    }

    /** A conta que hoje representa o dono desta, seguindo as migrações. */
    public synchronized IdConta contaAtual(IdConta conta) {
        return atual(conta);
    }

    private IdConta atual(IdConta conta) {
        Cadastro cadastro = cadastros.get(conta);
        while (cadastro != null && cadastro.substituidaPor != null) {
            conta = cadastro.substituidaPor;
            cadastro = cadastros.get(conta);
        }
        return conta;
    }

    /** Resume os dados de um pedido, para reconhecer repetições mesmo após reabrir o mundo. */
    private static String assinatura(String operacao, Object... dados) {
        StringBuilder texto = new StringBuilder(operacao);
        for (Object dado : dados) {
            texto.append('\u001f').append(dado);
        }
        return texto.toString();
    }

    private static String assinatura(String operacao, Cobranca c) {
        return assinatura(operacao, c.pagador(), c.recebedor(), c.valor(), c.motivo());
    }

    private Resultado validar(Cobranca c) {
        if (c == null || !pedidoValido(c.pedido()) || !contaValida(c.pagador())
                || !textoValido(c.motivo())
                || (c.recebedor() != null
                && (!contaValida(c.recebedor()) || c.recebedor().equals(c.pagador())))) {
            return Resultado.PEDIDO_INVALIDO;
        }
        return valorValido(c.valor()) ? null : Resultado.VALOR_INVALIDO;
    }

    private static Operacao operacaoDa(Cobranca c) {
        return new Operacao(TipoMovimento.COBRANCA, c.pedido().modId(), c.pagador(),
                c.recebedor() == null ? IdConta.EMISSAO : c.recebedor(), c.valor(), c.motivo());
    }

    private static boolean pedidoValido(Pedido p) {
        return p != null && p.modId() != null && MOD_ID.matcher(p.modId()).matches()
                && p.idPedido() != null && !p.idPedido().isBlank()
                && p.idPedido().length() <= TAMANHO_MAXIMO_PEDIDO;
    }

    private static boolean contaValida(IdConta conta) {
        return conta != null && !conta.doSistema();
    }

    private static boolean textoValido(String texto) {
        return texto != null && !texto.isBlank() && texto.length() <= TAMANHO_MAXIMO_MOTIVO;
    }

    private boolean valorValido(long valor) {
        return valor > 0 && valor <= regras.valorMaximoPorOperacao();
    }

    private Dia diaDeHoje() {
        return dias.computeIfAbsent(relogio.dia(), dia -> new Dia());
    }

    private record Atendido(String assinatura, Resposta resposta, long dia) {
    }

    private record CreditoDoDia(long dia, String modId) {
    }

    private record SaqueDeHoje(long dia, IdConta conta) {
    }

    private static final class Serie {
        private final IdConta conta;
        private final long dia;
        private final int[] restam;

        private Serie(IdConta conta, long dia, int[] restam) {
            this.conta = conta;
            this.dia = dia;
            this.restam = restam.clone();
        }

        private boolean vazia() {
            return Arrays.stream(restam).allMatch(n -> n == 0);
        }

        /** Quanto as notas que faltam voltar valem, em centavos. */
        private long valor() {
            long total = 0;
            for (int i = 0; i < restam.length; i++) {
                total += 100L * Cedulas.VALORES.get(i) * restam[i];
            }
            return total;
        }
    }

    private static final class Cadastro {
        private String nome;
        private boolean teste;
        private IdConta substituidaPor;
        private long saldoInicial;
    }

    private static final class Dia {
        private long criado;
        private long removido;
        private long vendas;
        private long saldoInicial;
    }

    private static final class Guardada {
        private final Cobranca cobranca;
        private final long diaCriada;
        private SituacaoCobranca situacao = SituacaoCobranca.PENDENTE;
        private UUID transacao;

        private Guardada(Cobranca cobranca, long diaCriada) {
            this.cobranca = cobranca;
            this.diaCriada = diaCriada;
        }

        private EstadoCobranca estado(UUID id) {
            return new EstadoCobranca(id, situacao, cobranca, transacao);
        }
    }
}
