package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
// mvn
// core
import io.github.dp3510.core.interfaces.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

public abstract class SavedEntitiesListCommandBase implements LxNonInteractiveCommandInt {

    // VARIABLES
    private static final long PURGE_TIMEOUT_MS = 60_000L * 10L;

    private final String sectionName;
    private final String rowsName;
    private final String emptyMessage;

    // CONSTRUCTORS
    protected SavedEntitiesListCommandBase(
        String sectionName,
        String rowsName,
        String emptyMessage
    ) {
        this.sectionName = sectionName;
        this.rowsName = rowsName;
        this.emptyMessage = emptyMessage;
    }

    // READ
    protected abstract Set<String> fetchSavedEntityIds();
    protected abstract Map<String, Long> fetchLastActivity();

    // OTHER
    @Override
    public void processing() {
        try {
            List<String> savedEntities = new ArrayList<>(fetchSavedEntityIds());
            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("TOTAL_ELEMENTS", savedEntities.size());

            if (savedEntities.size() == 0) {
                outputRows.put("MESSAGE", emptyMessage);
                Output.printSection(sectionName, outputRows);
                return;
            }

            Map<String, Long> lastActivity = fetchLastActivity();
            LinkedHashMap<String, Object> entityRows = new LinkedHashMap<>();

            for (int i = 0; i < savedEntities.size(); i++) {
                String entityId = savedEntities.get(i);
                Long lastActivityTime = lastActivity.get(entityId);

                long remainingSeconds = 0L;
                if (lastActivityTime != null)
                    remainingSeconds = Math.max(0L, (PURGE_TIMEOUT_MS - (System.currentTimeMillis() - lastActivityTime)) / 1000L);

                entityRows.put(entityId, remainingSeconds + " s");
            }

            outputRows.put(rowsName, entityRows);
            Output.printSection(sectionName, outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [" + getClass().getSimpleName() + "].", e);
        }
    }
}
