package io.github.yure_ks.kscash.api.cliente;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Os apps instalados. Outros mods registram os seus durante o
 * {@code FMLClientSetupEvent}, e eles aparecem sozinhos no telefone.
 */
public final class AppsDoTelefone {
    private static final Map<ResourceLocation, AppDoTelefone> APPS = new LinkedHashMap<>();

    /** @throws IllegalStateException se já existe um app com esse identificador */
    public static synchronized void registrar(AppDoTelefone app) {
        if (APPS.putIfAbsent(app.id(), app) != null) {
            throw new IllegalStateException("App já registrado: " + app.id());
        }
    }

    /** Os do KScash primeiro; os de outros mods depois, em ordem de identificador. */
    public static synchronized List<AppDoTelefone> todos() {
        List<AppDoTelefone> apps = new ArrayList<>(APPS.values());
        apps.sort(Comparator.comparing((AppDoTelefone a) -> !a.id().getNamespace().equals("kscash"))
                .thenComparing(a -> a.id().getNamespace().equals("kscash")
                        ? "" : a.id().toString()));
        return apps;
    }

    private AppsDoTelefone() {
    }
}
