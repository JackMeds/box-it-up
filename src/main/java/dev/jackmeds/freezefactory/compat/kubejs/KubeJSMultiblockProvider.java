package dev.jackmeds.freezefactory.compat.kubejs;

/**
 * Optional SPI provider interface discovered via {@link java.util.ServiceLoader} only when KubeJS is loaded.
 */
@FunctionalInterface
public interface KubeJSMultiblockProvider {
    void registerMultiblocks(KubeJSMultiblockEvent event);
}
