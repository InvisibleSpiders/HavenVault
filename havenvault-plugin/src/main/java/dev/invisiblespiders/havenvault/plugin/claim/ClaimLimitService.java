package dev.invisiblespiders.havenvault.plugin.claim;

import java.util.UUID;

public interface ClaimLimitService {

    int getLimit(UUID playerId);

    void setLimit(UUID playerId, int limit);

    void addChunks(UUID playerId, int chunks);

    void removeChunks(UUID playerId, int chunks);
}
