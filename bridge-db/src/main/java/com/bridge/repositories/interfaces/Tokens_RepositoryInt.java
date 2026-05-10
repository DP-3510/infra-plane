package com.bridge.repositories.interfaces;

import com.bridge.dto.Universal_DTO;
import com.bridge.models.token.Token_Model;
import java.util.List;

public interface Tokens_RepositoryInt {
    // READ
    public Universal_DTO<Boolean> exist(String tokenId);
    public Universal_DTO<Token_Model> findById(String tokenId);
    public Universal_DTO<List<Token_Model>> findAll();
    // WRITE
    //public void save(Token_Model token);
    //public void update(Token_Model token);

    // DELETE
    public Universal_DTO<String> deleteById(String tokenId);
}