package io.github.yure_ks.kscash.rede;

import io.github.yure_ks.kscash.nucleo.Empresa;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.nucleo.Oscilacao;
import io.github.yure_ks.kscash.nucleo.RegrasBolsa;
import net.minecraft.network.FriendlyByteBuf;

/** Preços, carteira e histórico. O servidor só manda para quem digitou a senha. */
public record PainelDaBolsa(Mercado.Painel painel) {
    /** Empresas da configuração e as retiradas dela que alguém ainda tem. */
    private static final int MAXIMO_DE_EMPRESAS = 4 * RegrasBolsa.MAXIMO_DE_EMPRESAS;

    public void escrever(FriendlyByteBuf dados) {
        dados.writeBoolean(painel.pausada());
        dados.writeVarInt(painel.corretagem());
        dados.writeVarInt(painel.segundos());
        dados.writeCollection(painel.cotacoes().stream().limit(MAXIMO_DE_EMPRESAS).toList(),
                (d, c) -> {
                    d.writeUtf(c.id(), Empresa.TAMANHO_DO_ID);
                    d.writeUtf(c.nome(), Empresa.TAMANHO_DO_NOME);
                    d.writeUtf(c.setor(), Empresa.TAMANHO_DO_NOME);
                    d.writeEnum(c.oscilacao());
                    d.writeBoolean(c.negociavel());
                    d.writeDouble(c.base());
                    d.writeVarInt(c.emitidas());
                    d.writeVarLong(c.preco());
                    d.writeInt(c.variacao());
                    d.writeVarInt(c.posicao().quantidade());
                    d.writeVarLong(c.posicao().custo());
                    d.writeVarLong(c.posicao().taxas());
                    d.writeCollection(c.historico(), FriendlyByteBuf::writeVarLong);
                });
        dados.writeCollection(painel.negocios(), (d, n) -> {
            d.writeVarLong(n.tick());
            d.writeUtf(n.empresa(), Empresa.TAMANHO_DO_ID);
            d.writeBoolean(n.compra());
            d.writeVarInt(n.quantidade());
            d.writeVarLong(n.valor());
            d.writeVarLong(n.taxa());
            d.writeLong(n.lucro());
        });
        dados.writeCollection(painel.noticias(), (d, n) -> {
            d.writeVarLong(n.tick());
            d.writeUtf(n.empresa(), Empresa.TAMANHO_DO_ID);
            d.writeBoolean(n.alta());
            d.writeVarInt(n.modelo());
        });
    }

    public static PainelDaBolsa ler(FriendlyByteBuf dados) {
        boolean pausada = dados.readBoolean();
        int corretagem = dados.readVarInt();
        int segundos = dados.readVarInt();
        var cotacoes = Listas.ler(dados, MAXIMO_DE_EMPRESAS, d -> new Mercado.Cotacao(
                d.readUtf(Empresa.TAMANHO_DO_ID), d.readUtf(Empresa.TAMANHO_DO_NOME),
                d.readUtf(Empresa.TAMANHO_DO_NOME), d.readEnum(Oscilacao.class), d.readBoolean(),
                d.readDouble(), d.readVarInt(), d.readVarLong(), d.readInt(),
                new Mercado.Posicao(d.readVarInt(), d.readVarLong(), d.readVarLong()),
                Listas.ler(d, Mercado.PONTOS_DO_HISTORICO, FriendlyByteBuf::readVarLong)));
        var negocios = Listas.ler(dados, Mercado.NEGOCIOS_POR_CONTA, d -> new Mercado.Negocio(
                d.readVarLong(), d.readUtf(Empresa.TAMANHO_DO_ID), d.readBoolean(),
                d.readVarInt(), d.readVarLong(), d.readVarLong(), d.readLong()));
        var noticias = Listas.ler(dados, Mercado.NOTICIAS, d -> new Mercado.Noticia(
                d.readVarLong(), d.readUtf(Empresa.TAMANHO_DO_ID), d.readBoolean(),
                d.readVarInt()));
        return new PainelDaBolsa(
                new Mercado.Painel(pausada, corretagem, segundos, cotacoes, negocios,
                        noticias));
    }
}
