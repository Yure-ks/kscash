package io.github.yure_ks.kscash.api;

/**
 * Números da economia num dia de Minecraft.
 *
 * @param criado       dinheiro novo criado por mods e administradores
 * @param removido     dinheiro que saiu de circulação (cobranças do sistema, menos estornos)
 * @param vendas       total das vendas registradas
 * @param saldoInicial dinheiro dado a contas novas, fora da conta da inflação
 * @param emCirculacao dinheiro que existe agora, e não apenas no dia
 */
public record Indicadores(long dia, long criado, long removido, long vendas,
                          long saldoInicial, long emCirculacao) {
}
