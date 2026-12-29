package io.github.yure_ks.kscash.rede;

import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * O que o servidor manda o telefone mostrar. Nunca leva senha nem saldo de quem não
 * entrou.
 *
 * @param conta    a conta deste telefone
 * @param ehDono   se quem está olhando é o dono da conta
 * @param erro     chave de tradução do que deu errado na última tentativa, ou vazio
 * @param avisos   só vai preenchido para o dono
 */
public record EstadoDoTelefone(UUID conta, String nome, boolean ehDono, Acesso acesso,
                               int segundosBloqueado, int tentativas, String erro,
                               List<CaixaDeAvisos.Aviso> avisos, int naoLidos) {
    public enum Acesso {
        CRIAR_SENHA, DONO_SEM_SENHA, PEDIR_SENHA, BLOQUEADO, LIBERADO, INDISPONIVEL
    }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeUUID(conta);
        dados.writeUtf(nome, 64);
        dados.writeBoolean(ehDono);
        dados.writeEnum(acesso);
        dados.writeVarInt(segundosBloqueado);
        dados.writeVarInt(tentativas);
        dados.writeUtf(erro, 64);
        dados.writeVarInt(avisos.size());
        avisos.forEach(aviso -> escreverAviso(dados, aviso));
        dados.writeVarInt(naoLidos);
    }

    public static EstadoDoTelefone ler(FriendlyByteBuf dados) {
        UUID conta = dados.readUUID();
        String nome = dados.readUtf(64);
        boolean ehDono = dados.readBoolean();
        Acesso acesso = dados.readEnum(Acesso.class);
        int segundos = dados.readVarInt();
        int tentativas = dados.readVarInt();
        String erro = dados.readUtf(64);
        int quantos = dados.readVarInt();
        if (quantos < 0 || quantos > CaixaDeAvisos.MAXIMO) {
            throw new IllegalArgumentException("Avisos demais: " + quantos);
        }
        List<CaixaDeAvisos.Aviso> avisos = new ArrayList<>(quantos);
        for (int i = 0; i < quantos; i++) {
            avisos.add(lerAviso(dados));
        }
        return new EstadoDoTelefone(conta, nome, ehDono, acesso, segundos, tentativas, erro,
                List.copyOf(avisos), dados.readVarInt());
    }

    static void escreverAviso(FriendlyByteBuf dados, CaixaDeAvisos.Aviso aviso) {
        dados.writeVarLong(aviso.tick());
        dados.writeUtf(aviso.tipo(), 32);
        dados.writeLong(aviso.valor());
        dados.writeUtf(aviso.outro(), 64);
        dados.writeUtf(aviso.motivo(), 256);
    }

    static CaixaDeAvisos.Aviso lerAviso(FriendlyByteBuf dados) {
        return new CaixaDeAvisos.Aviso(dados.readVarLong(), dados.readUtf(32), dados.readLong(),
                dados.readUtf(64), dados.readUtf(256));
    }
}
