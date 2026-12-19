package org.julihyrostudio.easypipe.production.api;

import org.julihyrostudio.easypipe.production.api.policy.DistributionPolicy;
import org.julihyrostudio.easypipe.production.api.port.ContainerPortAdapter;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewProvider;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public final class EasyPipeApi {
    private static final List<ContainerPortAdapter> CONTAINER_ADAPTERS = new CopyOnWriteArrayList<>();
    private static final Map<String, DistributionPolicy> POLICIES = new ConcurrentHashMap<>();
    private static final List<NetworkPreviewProvider> PREVIEW_PROVIDERS = new CopyOnWriteArrayList<>();

    private EasyPipeApi() {
    }

    public static void registerContainerAdapter(ContainerPortAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter");
        if (!CONTAINER_ADAPTERS.contains(adapter)) {
            CONTAINER_ADAPTERS.add(adapter);
        }
    }

    public static List<ContainerPortAdapter> containerAdapters() {
        List<ContainerPortAdapter> sorted = new ArrayList<>(CONTAINER_ADAPTERS);
        sorted.sort(Comparator.comparingInt(ContainerPortAdapter::priority).reversed());
        return List.copyOf(sorted);
    }

    public static void registerDistributionPolicy(DistributionPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        POLICIES.put(policy.id(), policy);
    }

    public static Optional<DistributionPolicy> findPolicy(String id) {
        return Optional.ofNullable(POLICIES.get(id));
    }

    public static void registerPreviewProvider(NetworkPreviewProvider provider) {
        Objects.requireNonNull(provider, "provider");
        if (!PREVIEW_PROVIDERS.contains(provider)) {
            PREVIEW_PROVIDERS.add(provider);
        }
    }

    public static List<NetworkPreviewProvider> previewProviders() {
        List<NetworkPreviewProvider> sorted = new ArrayList<>(PREVIEW_PROVIDERS);
        sorted.sort(Comparator.comparingInt(NetworkPreviewProvider::priority).reversed());
        return List.copyOf(sorted);
    }

    public static void clearRegistriesForTest() {
        CONTAINER_ADAPTERS.clear();
        POLICIES.clear();
        PREVIEW_PROVIDERS.clear();
    }
}
