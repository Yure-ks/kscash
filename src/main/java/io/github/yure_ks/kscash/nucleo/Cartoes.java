package io.github.yure_ks.kscash.nucleo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Qual é o cartão que vale em cada conta. Cada conta tem no máximo um: emitir outro cancela
 * o anterior. O número é fictício.
 */
public final class Cartoes {
    /** Começa com 9, que as bandeiras de cartão de verdade não usam. */
    private static final String PREFIXO = "9057";

    private final Random sorteio;
    private final Map<UUID, String> numeros = new LinkedHashMap<>();

    public Cartoes(Random sorteio) {
        this.sorteio = sorteio;
    }

    /** O número do cartão que vale nesta conta, se ela já teve um. */
    public synchronized Optional<String> numeroDe(UUID conta) {
        return Optional.ofNullable(numeros.get(conta));
    }

    public synchronized boolean vale(UUID conta, String numero) {
        return numero != null && numero.equals(numeros.get(conta));
    }

    /** Um número novo, diferente dos outros; o cartão anterior da conta deixa de valer. */
    public synchronized String emitir(UUID conta) {
        String numero;
        do {
            StringBuilder novo = new StringBuilder(PREFIXO);
            while (novo.length() < 16) {
                novo.append(sorteio.nextInt(10));
            }
            numero = novo.toString();
        } while (numeros.containsValue(numero));
        numeros.put(Objects.requireNonNull(conta), numero);
        return numero;
    }

    /** O cartão da conta deixa de valer. Devolve false se ela não tinha. */
    public synchronized boolean cancelar(UUID conta) {
        return numeros.remove(conta) != null;
    }

    public synchronized Map<UUID, String> exportar() {
        return new LinkedHashMap<>(numeros);
    }

    public synchronized void restaurar(Map<UUID, String> gravados) {
        numeros.clear();
        numeros.putAll(gravados);
    }

    /** Em grupos de quatro, como num cartão: "9057 1234 5678 9012". */
    public static String formatar(String numero) {
        return numero.replaceAll("(.{4})(?=.)", "$1 ");
    }
}
