package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Leitura de listas com um tamanho máximo, para um pacote errado não gastar memória. */
final class Listas {
    static <T> List<T> ler(FriendlyByteBuf dados, int maximo, Function<FriendlyByteBuf, T> item) {
        int quantos = dados.readVarInt();
        if (quantos < 0 || quantos > maximo) {
            throw new IllegalArgumentException("Lista grande demais: " + quantos);
        }
        List<T> lista = new ArrayList<>(quantos);
        for (int i = 0; i < quantos; i++) {
            lista.add(item.apply(dados));
        }
        return List.copyOf(lista);
    }

    private Listas() {
    }
}
