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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * A única autoridade sobre o dinheiro. Toda mudança de saldo passa por aqui,
 * uma de cada vez. Os avisos ao {@link Vigia} são feitos fora do bloqueio.
 */
public final class Economia {
    public static final int TAMANHO_MAXIMO_MOTIVO = 100;
    public static final int TAMANHO_MAXIMO_PEDIDO = 128;

    private static final Pattern MOD_ID = Pattern.compile("[a-z][a-z0-9_.-]{1,63}");
    private static final System.Logger LOG = System.getLogger("kscash");

    private final RegrasEconomia regras;
    private final Relogio relogio;
    private final Vigia vigia;

    private final LivroCaixa livro = new LivroCaixa();
    private final Map<Pedido, Atendido> atendidos = new HashMap<>();
    private final Map<UUID, Guardada> cobrancas = new LinkedHashMap<>();
    private final Map<UUID, Long> estornado = new HashMap<>();
    private final Map<CreditoDoDia, Long> creditado = new HashMap<>();
    private final Map<Long, Dia> dias = new HashMap<>();
    private boolean bloqueada;

    public Economia(RegrasEconomia regras, Relogio relogio, Vigia vigia) {
        this.regras = regras;
        this.relogio = relogio;
        this.vigia = vigia;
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
            if (regras.saldoInicial() > 0) {
                resposta = efetuar(operacao);
            }
        }
        if (resposta != null && resposta.sucesso()) {
            avisar(operacao, resposta.id());
        }
        return true;
    }

    public synchronized boolean existe(IdConta conta) {
        return conta != null && livro.existe(conta);
    }

    public synchronized OptionalLong saldo(IdConta conta) {
        return existe(conta) ? OptionalLong.of(livro.saldo(conta)) : OptionalLong.empty();
    }

    // ----- Operações dos mods e dos jogadores -----

    public Resposta cobrar(Cobranca cobranca) {
        Resultado erro = validar(cobranca);
        if (erro != null) {
            return Resposta.falha(erro);
        }
        Operacao operacao = operacaoDa(cobranca);
        return atender(cobranca.pedido(), new Conteudo("cobrar", cobranca), operacao,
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
        return atender(t.pedido(), new Conteudo("transferir", t), operacao,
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
        return atender(credito.pedido(), new Conteudo("creditar", credito), operacao, () -> {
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
        Conteudo conteudo = new Conteudo("estornar", estorno);
        if (original == null || original.tipo() != TipoMovimento.COBRANCA) {
            return atender(estorno.pedido(), conteudo, null,
                    () -> Resposta.falha(Resultado.NAO_ENCONTRADA));
        }
        if (!original.autor().equals(modId)) {
            return atender(estorno.pedido(), conteudo, null,
                    () -> Resposta.falha(Resultado.SEM_PERMISSAO));
        }
        Operacao operacao = new Operacao(TipoMovimento.ESTORNO, modId, original.para(),
                original.de(), estorno.valor(), estorno.motivo());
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
        return atender(venda.pedido(), new Conteudo("venda", venda), null, () -> {
            if (!livro.existe(venda.comprador())
                    || (venda.vendedor() != null && !livro.existe(venda.vendedor()))) {
                return Resposta.falha(Resultado.CONTA_INEXISTENTE);
            }
            diaDeHoje().vendas += venda.valor();
            return Resposta.ok(UUID.randomUUID());
        });
    }

    // ----- Cobranças à distância -----

    public Resposta criarCobranca(Cobranca cobranca) {
        Resultado erro = validar(cobranca);
        if (erro != null) {
            return Resposta.falha(erro);
        }
        return atender(cobranca.pedido(), new Conteudo("criarCobranca", cobranca), null, () -> {
            if (!livro.existe(cobranca.pagador())
                    || (cobranca.recebedor() != null && !livro.existe(cobranca.recebedor()))) {
                return Resposta.falha(Resultado.CONTA_INEXISTENTE);
            }
            if (cobrancasPendentes(cobranca.pagador()).size() >= regras.maximoCobrancasPendentes()) {
                return Resposta.falha(Resultado.LIMITE_EXCEDIDO);
            }
            UUID id = UUID.randomUUID();
            cobrancas.put(id, new Guardada(cobranca, relogio.dia()));
            return Resposta.ok(id);
        });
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
        if (!livro.integro()) {
            bloqueada = true;
            LOG.log(System.Logger.Level.ERROR,
                    "As contas do KScash não fecham. Operações bloqueadas.");
        }
        return !bloqueada;
    }

    // ----- Consultas -----

    /** Os movimentos mais recentes primeiro. */
    public synchronized List<Movimento> historico(IdConta conta, int maximo) {
        List<Movimento> movimentos = new ArrayList<>();
        List<Transacao> extrato = conta == null ? List.of() : livro.extrato(conta);
        for (int i = extrato.size() - 1; i >= 0 && movimentos.size() < maximo; i--) {
            Transacao t = extrato.get(i);
            boolean saiu = t.de().equals(conta);
            IdConta outra = saiu ? t.para() : t.de();
            movimentos.add(new Movimento(t.id(), t.tipo(), t.tick(),
                    saiu ? -t.valor() : t.valor(),
                    outra.doSistema() ? null : outra, t.autor(), t.motivo()));
        }
        return movimentos;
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
    private Resposta atender(Pedido pedido, Conteudo conteudo, Operacao operacao,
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
                atendidos.put(pedido, new Atendido(conteudo, resposta));
            }
        }
        if (operacao != null && resposta.sucesso()) {
            avisar(operacao, resposta.id());
        }
        return resposta;
    }

    private Resposta respostaAnterior(Pedido pedido, Conteudo conteudo) {
        Atendido atendido = atendidos.get(pedido);
        if (atendido == null) {
            return null;
        }
        return atendido.conteudo().equals(conteudo)
                ? atendido.resposta()
                : Resposta.falha(Resultado.PEDIDO_CONFLITANTE);
    }

    /** Chamar somente sob bloqueio. */
    private Resposta efetuar(Operacao operacao) {
        if (bloqueada) {
            return Resposta.falha(Resultado.BLOQUEADO);
        }
        Transacao t = new Transacao(UUID.randomUUID(), operacao.tipo(), relogio.tick(),
                operacao.origem(), operacao.destino(), operacao.valor(), operacao.autor(),
                operacao.motivo());
        Resultado resultado = livro.registrar(t);
        if (resultado != Resultado.SUCESSO) {
            return Resposta.falha(resultado);
        }
        contabilizar(operacao);
        return Resposta.ok(t.id());
    }

    private void contabilizar(Operacao operacao) {
        Dia dia = diaDeHoje();
        long valor = operacao.valor();
        boolean saiuDaEmissao = IdConta.EMISSAO.equals(operacao.origem());
        if (operacao.tipo() == TipoMovimento.SALDO_INICIAL) {
            dia.saldoInicial += valor;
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

    private record Conteudo(String operacao, Object dados) {
    }

    private record Atendido(Conteudo conteudo, Resposta resposta) {
    }

    private record CreditoDoDia(long dia, String modId) {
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
