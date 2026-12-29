package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Do cliente para o servidor. O pedido não diz de quem é a conta: o servidor sabe qual
 * telefone abriu para este jogador e confere tudo por conta própria.
 */
public record PedidoDoTelefone(Acao acao, String senha) {
    public enum Acao { ABRIR_PELO_ATALHO, CRIAR_SENHA, ENTRAR, MARCAR_LIDOS, FECHAR }

    public PedidoDoTelefone(Acao acao) {
        this(acao, "");
    }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeEnum(acao);
        dados.writeUtf(senha, 6);
    }

    public static PedidoDoTelefone ler(FriendlyByteBuf dados) {
        return new PedidoDoTelefone(dados.readEnum(Acao.class), dados.readUtf(6));
    }
}
