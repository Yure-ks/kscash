package io.github.yure_ks.kscash.api.cliente;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/**
 * Um app do Ks phone.
 *
 * @param id         identificador único, como {@code meumod:loja}
 * @param nome       o nome mostrado embaixo do ícone
 * @param icone      imagem de 16x16, como {@code meumod:textures/gui/loja.png}
 * @param cor        cor do fundo do ícone, no formato {@code 0xFFRRGGBB}
 * @param exigeSenha se o dono do telefone precisa digitar a senha do banco para abrir.
 *                   Isto protege só a tela: quem move dinheiro é o servidor, pela API
 * @param pagina     cria a primeira tela do app, cada vez que ele é aberto
 */
public record AppDoTelefone(ResourceLocation id, Component nome, ResourceLocation icone,
                            int cor, boolean exigeSenha, Supplier<PaginaDoTelefone> pagina) {
}
