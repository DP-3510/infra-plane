package bridge_db.repositories.interfaces;
// java
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
// own
import bridge_db.models.token.Token_Model;

public interface Tokens_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String tokenId);
    public ProcessingResult<Token_Model> fetchById(String tokenId);
    public ProcessingResult<List<Token_Model>> fetchAll();
    // WRITE
    public ProcessingResult<String> place(Token_Model token);
    public ProcessingResult<String> replaceById(Token_Model token);

    // DELETE
    public ProcessingResult<String> removeById(String tokenId);
}