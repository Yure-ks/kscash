package io.github.yure_ks.kscash.api.cliente;

/** O que uma tela de app pode pedir ao telefone que a mostra. */
public interface Telefone {
    /** Canto esquerdo da área do app, em pontos da interface. */
    int esquerda();

    /** Topo da área do app, já abaixo do título. */
    int topo();

    int largura();

    int altura();

    /** Mostra outra tela por cima; o botão de voltar retorna a esta. */
    void abrir(PaginaDoTelefone pagina);

    void voltar();

    /** Volta à tela inicial do telefone. */
    void inicio();

    /** Nome do jogador dono da conta deste telefone. */
    String nomeDaConta();

    /** Se quem está usando é o dono. */
    boolean ehDono();
}
