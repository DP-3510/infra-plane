package io.github.dp3510.infra_plane.repositories.interfaces;
// java
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.token.Token_Model;

public interface Tokens_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String tokenId);
    public ProcessingResult<Token_Model> fetchById(String tokenId);
    // batch fetch (st-15a): chunked Filters.in("_id", ...) reads by
    // INFRA_PLANE_UNIVERSAL_BATCH_SIZE — ids that resolve to no document
    // are simply absent from the returned list, never an error
    public ProcessingResult<List<Token_Model>> fetchByIds(List<String> ids);
    // WRITE
    public ProcessingResult<String> place(Token_Model token);
    public ProcessingResult<String> replaceById(Token_Model token);
    // DELETE
    public ProcessingResult<String> removeById(String tokenId);
}