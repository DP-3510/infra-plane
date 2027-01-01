package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
import org.springframework.stereotype.Service;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.universal.UniversalScanCursor;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

@Service
public class Configs_Service {
    // VARIABLES
    private final Configs_RepositoryImpl configsRepository;

    // CONSTRUCTORS
    public Configs_Service(
        Configs_RepositoryImpl configsRepositoryImpl
    ) {
        this.configsRepository = configsRepositoryImpl;
    }

    // READ
    public ProcessingResult<Boolean> checkExistanceById(
        String requestMakerId,
        String authHashKey,
        String id
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getConfigsCollectionName(), Permissions_Model.READ))
                return configsRepository.checkExistanceById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking config existance by id", e);
        }
    }

    public ProcessingResult<Config_Model> fetchById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getConfigsCollectionName(), Permissions_Model.READ))
                return configsRepository.fetchById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching config by id", e);
        }
    }

    // WRITE
    public ProcessingResult<String> place(
        String requestMakerId, 
        String authHashKey, 
        Config_Model newConfig
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getConfigsCollectionName(), Permissions_Model.WRITE))
                return configsRepository.place(newConfig);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing config", e);
        }
    }

    public ProcessingResult<String> replaceById(
        String requestMakerId, 
        String authHashKey, 
        Config_Model configToUpdate
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getConfigsCollectionName(), Permissions_Model.WRITE))
                return configsRepository.replaceById(configToUpdate);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing config by id", e);
        }
    }

    // DELETE
    public ProcessingResult<String> removeById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getConfigsCollectionName(), Permissions_Model.DELETE))
                return configsRepository.removeById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing config by id", e);
        }
    }
    
    // OTHER
    public ProcessingResult<Config_Model> fetchOwnedById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            if (SecurityController.hasAccessForConfig(requestMakerId, authHashKey, id))
                return configsRepository.fetchById(id);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned config by id", e);
        }
    }

    public ProcessingResult<List<Config_Model>> fetchOwnedList(
        String requestMakerId, 
        String authHashKey
    ) {
        try {
            if(SecurityController.isServiceAuthorized(requestMakerId, authHashKey)) {
                List<String> ownedConfigs = QuickEntitiesAccess.fetchService(requestMakerId).getOwnedConfigs();
                List<Config_Model> configs = new ArrayList<>();

                for (int i = 0; i < ownedConfigs.size(); i++) {
                    Config_Model config = QuickEntitiesAccess.fetchConfig(ownedConfigs.get(i));
                    
                    if (config != null) {
                        if (config.getIsActive() && SecurityController.approveConfigOwnerShip(requestMakerId, ownedConfigs.get(i))) {
                            configs.add(config);
                        }
                    }
                }
                return ProcessingResult.success(LogStatus.INFO, "Successfully fetched owned available config list", configs);
            }

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned configs list", e);
        }
    }

    // PAGINATED OWNED LIST (audit A3 / step st-23)
    // additive optional ?limit=&cursor= variant of fetchOwnedList; the
    // unpaginated method above is untouched so callers that send neither
    // parameter keep the exact legacy wire shape (a bare JSON array under
    // ProcessingResult.data). Pagination semantics:
    //  - limit bounds the OWNED-ID WINDOW scanned per page, NOT the number
    //    of returned items — the window is taken from the service's
    //    ownedConfigs list AFTER the cursor position and BEFORE the
    //    ownership/isActive filter, so a page may legitimately return
    //    fewer than limit items (short pages) or even zero while
    //    hasMore is still true;
    //  - limit absent -> the window runs to the end of the owned-id list
    //    (equivalent to "the rest"), nextCursor is always null;
    //  - limit present must be >= 1, otherwise WARNING;
    //  - cursor absent/blank -> first page; a malformed cursor is a clean
    //    error, never an exception;
    //  - nextCursor is non-null iff hasMore is true; hasMore means
    //    "unconsumed owned-id entries remain" — the following page may
    //    still return an empty items list when every remaining entry is
    //    filtered out, and only the page that consumes the tail gets
    //    nextCursor == null;
    //  - pages are disjoint and cover every owned-id entry exactly once
    //    as long as the owned list does not change between calls; if it
    //    does, the cursor still resolves by (index, id) and degrades to
    //    an honest WARNING instead of silently restarting or looping.
    public ProcessingResult<OwnedListPage> fetchOwnedListPage(
        String requestMakerId,
        String authHashKey,
        Integer limit,
        String cursor
    ) {
        try {
            if (!SecurityController.isServiceAuthorized(requestMakerId, authHashKey))
                return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");

            if (limit != null && limit < 1)
                return ProcessingResult.error(LogStatus.WARNING, "Variable [limit] must be a positive integer, got [" + limit + "].");

            Service_Model service = QuickEntitiesAccess.fetchService(requestMakerId);
            List<String> ownedConfigs = (service != null && service.getOwnedConfigs() != null)
                ? service.getOwnedConfigs()
                : new ArrayList<>();

            ProcessingResult<Integer> startResult = resolveOwnedListStart(ownedConfigs, cursor);
            if (!startResult.getSuccess())
                return ProcessingResult.error(startResult.getLogStatus(), startResult.getMessage());

            int start = startResult.getData();
            int end = ownedConfigs.size();
            if (limit != null)
                end = (int) Math.min((long) ownedConfigs.size(), (long) start + limit.longValue());

            List<Config_Model> configs = new ArrayList<>();
            for (int i = start; i < end; i++) {
                String configId = ownedConfigs.get(i);
                // id-less owned entries can never resolve to a config and
                // must not fail the whole page through a repository miss
                if (configId == null || configId.isEmpty())
                    continue;

                Config_Model config = QuickEntitiesAccess.fetchConfig(configId);

                if (config != null) {
                    if (config.getIsActive() && SecurityController.approveConfigOwnerShip(requestMakerId, configId)) {
                        configs.add(config);
                    }
                }
            }

            boolean hasMore = end < ownedConfigs.size();
            String nextCursor = null;
            if (hasMore) {
                ProcessingResult<String> cursorResult = encodeOwnedListCursor(ownedConfigs, start, end);
                if (!cursorResult.getSuccess())
                    return ProcessingResult.error(cursorResult.getLogStatus(), cursorResult.getMessage());
                nextCursor = cursorResult.getData();
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully fetched owned available config list page", new OwnedListPage(configs, nextCursor, hasMore));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned configs list page", e);
        }
    }

    // CURSOR HELPERS — the opaque token reuses the UniversalScanCursor
    // Base64-url "<long>:<id>" codec verbatim (mechanics per remediation
    // design A3); for owned-id lists the long slot carries the INDEX of
    // the last consumed owned-id entry instead of a timestamp — the id
    // slot still carries that entry's id so the position can be
    // re-validated against a mutated owned list
    private static ProcessingResult<Integer> resolveOwnedListStart(
        List<String> ownedIds,
        String cursor
    ) {
        try {
            if (cursor == null || cursor.isBlank())
                return ProcessingResult.success(LogStatus.INFO, "No owned-list cursor given; starting at the first owned id.", 0);

            ProcessingResult<UniversalScanCursor> decodeResult = UniversalScanCursor.decode(cursor);
            if (!decodeResult.getSuccess())
                return ProcessingResult.error(decodeResult.getLogStatus(), decodeResult.getMessage());

            UniversalScanCursor decoded = decodeResult.getData();
            long index = decoded.getLastTimeUs();
            String id = decoded.getLastId();

            // fast path: the recorded (index, id) pair still matches the
            // owned list verbatim — the common no-mutation case
            if (index >= 0 && index < ownedIds.size() && id.equals(ownedIds.get((int) index)))
                return ProcessingResult.success(LogStatus.INFO, "Owned-list cursor resolved at index [" + index + "].", (int) index + 1);

            // the list mutated but the anchor id survived elsewhere —
            // resume after its first occurrence; bounded because the id
            // was consumed exactly once by the issuing page
            int found = ownedIds.indexOf(id);
            if (found >= 0)
                return ProcessingResult.success(LogStatus.INFO, "Owned-list cursor anchor id found at index [" + found + "] after list mutation.", found + 1);

            return ProcessingResult.error(LogStatus.WARNING, "The pagination cursor does not match the current owned list; restart pagination from the first page.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving the owned-list cursor.", e);
        }
    }

    // anchors the cursor on the LAST owned-id entry of the consumed
    // window that carries a non-empty id; trailing id-less entries are
    // re-scanned by the next page (they can never produce items anyway)
    private static ProcessingResult<String> encodeOwnedListCursor(
        List<String> ownedIds,
        int windowStart,
        int windowEnd
    ) {
        try {
            int anchor = windowEnd - 1;
            while (anchor >= windowStart) {
                String id = ownedIds.get(anchor);
                if (id != null && !id.isEmpty())
                    break;
                anchor--;
            }

            if (anchor < windowStart)
                return ProcessingResult.error(LogStatus.WARNING, "Cannot continue owned-list pagination: no entry in the consumed window carries an id.");

            return UniversalScanCursor.encode(anchor, ownedIds.get(anchor));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while encoding the owned-list cursor.", e);
        }
    }

    // PAGE ENVELOPE — only used when at least one of ?limit=/?cursor= is
    // present; the unpaginated fetchOwnedList keeps returning the bare
    // List so existing consumers see no wire change
    public static class OwnedListPage {
        // VARIABLES
        private List<Config_Model> items;
        private String nextCursor;
        private boolean hasMore;

        // CONSTRUCTORS
        public OwnedListPage(
        ) {}

        public OwnedListPage(
            List<Config_Model> items,
            String nextCursor,
            boolean hasMore
        ) {
            this.items = items;
            this.nextCursor = nextCursor;
            this.hasMore = hasMore;
        }

        // GETTERS & SETTERS
        public List<Config_Model> getItems() { return this.items; }
        public void setItems(List<Config_Model> items) { this.items = items; }

        public String getNextCursor() { return this.nextCursor; }
        public void setNextCursor(String nextCursor) { this.nextCursor = nextCursor; }

        public boolean getHasMore() { return this.hasMore; }
        public void setHasMore(boolean hasMore) { this.hasMore = hasMore; }
    }
}
