package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;

// in-memory Tokens_RepositoryInt for execution tests — fetchById resolves
// ids present in the backing map; failingIds return an error result,
// throwingIds escape as RuntimeException (drives a real task FAILURE
// through QuickEntitiesAccess -> processTask), and blockFetches parks
// every fetch between two latches so tests can cancel mid-run
public class FakeTokensRepository implements Tokens_RepositoryInt {

    // CONSTANTS
    private static final long FETCH_BLOCK_TIMEOUT_MILLIS = 15000L;

    // VARIABLES
    private final Map<String, Token_Model> tokens = new HashMap<>();
    private final Set<String> failingIds = new HashSet<>();
    private final Set<String> throwingIds = new HashSet<>();
    private volatile CountDownLatch fetchBlockEntered;
    private volatile CountDownLatch fetchBlockRelease;

    // CONSTRUCTORS
    public FakeTokensRepository(

    ) {
    }

    // TOKENS_REPOSITORY_INT
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String tokenId
    ) {
        try {
            return ProcessingResult.success(LogStatus.INFO, "Checked token existence [" + tokenId + "].", this.tokens.containsKey(tokenId));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking token existence.", e);
        }
    }

    @Override
    public ProcessingResult<Token_Model> fetchById(
        String tokenId
    ) {
        try {
            awaitFetchBlock();

            if (this.throwingIds.contains(tokenId))
                throw new RuntimeException("Token [" + tokenId + "] fetch threw on purpose.");

            if (this.failingIds.contains(tokenId))
                return ProcessingResult.error(LogStatus.ERROR, "Token [" + tokenId + "] fetch failed on purpose.");

            Token_Model token = this.tokens.get(tokenId);

            if (token == null)
                return ProcessingResult.error(LogStatus.WARNING, "Token [" + tokenId + "] does not exist.");

            return ProcessingResult.success(LogStatus.INFO, "Token [" + tokenId + "] fetched.", token);
        }
        catch (RuntimeException e) {
            // throwingIds must escape fetchById so the exception reaches
            // QuickEntitiesAccess.fetchToken and fails the task for real
            throw e;
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ProcessingResult.error(LogStatus.WARNING, "Token [" + tokenId + "] fetch was interrupted.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching token.", e);
        }
    }

    @Override
    public ProcessingResult<List<Token_Model>> fetchByIds(
        List<String> ids
    ) {
        try {
            // one batch call parks once on the fetch block — the latch
            // contract counts calls, not ids
            awaitFetchBlock();

            List<Token_Model> found = new ArrayList<>();

            if (ids != null) {
                for (String id : ids) {
                    if (this.throwingIds.contains(id))
                        throw new RuntimeException("Token [" + id + "] fetch threw on purpose.");

                    // failingIds stay unresolved — the batch seam has no
                    // per-id error channel, so a scripted failure is
                    // simply absent from the result like a missing id
                    if (this.failingIds.contains(id))
                        continue;

                    Token_Model token = this.tokens.get(id);

                    if (token != null)
                        found.add(token);
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Tokens fetched by ids.", found);
        }
        catch (RuntimeException e) {
            // same escape contract as fetchById — a throwing id must
            // reach the caller as an exception, not a result
            throw e;
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ProcessingResult.error(LogStatus.WARNING, "Tokens fetch by ids was interrupted.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching tokens by ids.", e);
        }
    }

    @Override
    public ProcessingResult<String> place(
        Token_Model token
    ) {
        try {
            if (token == null || token.getId() == null)
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");

            this.tokens.put(token.getId(), token);
            return ProcessingResult.success(LogStatus.INFO, "Token placed.", token.getId());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing token.", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        Token_Model token
    ) {
        return place(token);
    }

    @Override
    public ProcessingResult<String> removeById(
        String tokenId
    ) {
        try {
            this.tokens.remove(tokenId);
            return ProcessingResult.success(LogStatus.INFO, "Token removed.", tokenId);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing token.", e);
        }
    }

    // TOOLS
    public void putToken(
        String id
    ) {
        Token_Model token = new Token_Model();
        token.setId(id);
        this.tokens.put(id, token);
    }

    public void failFetchFor(
        String id
    ) {
        this.failingIds.add(id);
    }

    public void throwFetchFor(
        String id
    ) {
        this.throwingIds.add(id);
    }

    // parks every fetchById call between the two latches — entered
    // counts down when the first fetch arrives, release lets them through
    public void blockFetches(
        CountDownLatch entered,
        CountDownLatch release
    ) {
        this.fetchBlockEntered = entered;
        this.fetchBlockRelease = release;
    }

    private void awaitFetchBlock(
    ) throws InterruptedException {
        CountDownLatch entered = this.fetchBlockEntered;
        CountDownLatch release = this.fetchBlockRelease;

        if (entered == null || release == null)
            return;

        entered.countDown();
        release.await(FETCH_BLOCK_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
    }
}
