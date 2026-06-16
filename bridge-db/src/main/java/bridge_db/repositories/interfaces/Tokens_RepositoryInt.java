package bridge_db.repositories.interfaces;

import core.tools.debugging.ProcessingResult;
import bridge_db.models.token.Token_Model;
import java.util.List;

public interface Tokens_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String tokenId);
    public ProcessingResult<Token_Model> fetchById(String tokenId);
    public ProcessingResult<List<Token_Model>> fetchAll();
    // WRITE
    //public void save(Token_Model token);
    //public void update(Token_Model token);

    // DELETE
    public ProcessingResult<String> removeById(String tokenId);
}