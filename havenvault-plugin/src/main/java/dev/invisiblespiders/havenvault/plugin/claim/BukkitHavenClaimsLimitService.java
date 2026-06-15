package dev.invisiblespiders.havenvault.plugin.claim;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicesManager;

public final class BukkitHavenClaimsLimitService implements ClaimLimitService {

    private static final String SERVICE_CLASS = "com.invisiblespiders.havenclaims.api.limit.HavenClaimsLimitService";

    private final Object delegate;
    private final Method getLimit;
    private final Method setLimit;
    private final Method addChunks;
    private final Method removeChunks;

    private BukkitHavenClaimsLimitService(
        Object delegate,
        Method getLimit,
        Method setLimit,
        Method addChunks,
        Method removeChunks
    ) {
        this.delegate = delegate;
        this.getLimit = getLimit;
        this.setLimit = setLimit;
        this.addChunks = addChunks;
        this.removeChunks = removeChunks;
    }

    public static Optional<ClaimLimitService> resolve(
        PluginManager pluginManager,
        ServicesManager servicesManager,
        Logger logger
    ) {
        try {
            Plugin landClaims = pluginManager.getPlugin("HavenClaims");
            if (landClaims == null || !landClaims.isEnabled()) {
                logger.info("HavenClaims not installed - claim chunk upgrades disabled.");
                return Optional.empty();
            }
            Class<?> serviceClass = Class.forName(
                SERVICE_CLASS,
                true,
                landClaims.getClass().getClassLoader()
            );
            Object service = servicesManager.load(serviceClass);
            if (service == null) {
                logger.warning("HavenClaims limit service is unavailable - claim chunk upgrades disabled.");
                return Optional.empty();
            }
            return Optional.of(new BukkitHavenClaimsLimitService(
                service,
                serviceClass.getMethod("getLimit", UUID.class),
                serviceClass.getMethod("setLimit", UUID.class, int.class),
                serviceClass.getMethod("addChunks", UUID.class, int.class),
                serviceClass.getMethod("removeChunks", UUID.class, int.class)
            ));
        } catch (ClassNotFoundException e) {
            logger.info("HavenClaims API not available - claim chunk upgrades disabled.");
            return Optional.empty();
        } catch (NoSuchMethodException e) {
            logger.warning("HavenClaims API is incompatible with HavenVault: " + e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public int getLimit(UUID playerId) {
        return (Integer) invoke(getLimit, playerId);
    }

    @Override
    public void setLimit(UUID playerId, int limit) {
        invoke(setLimit, playerId, limit);
    }

    @Override
    public void addChunks(UUID playerId, int chunks) {
        invoke(addChunks, playerId, chunks);
    }

    @Override
    public void removeChunks(UUID playerId, int chunks) {
        invoke(removeChunks, playerId, chunks);
    }

    private Object invoke(Method method, Object... args) {
        try {
            return method.invoke(delegate, args);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot access HavenClaims limit service method " + method.getName(), e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("HavenClaims limit service method failed: " + method.getName(), cause);
        }
    }
}
