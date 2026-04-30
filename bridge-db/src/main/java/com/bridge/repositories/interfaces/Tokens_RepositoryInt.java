package com.bridge.repositories.interfaces;

import com.bridge.models.token.Token_Model;

import java.util.List;
import java.util.Optional;

public interface Tokens_RepositoryInt {
    // READ
    public boolean exist(String tokenId);
    public Optional<Token_Model> findById(String tokenId);
    public List<Token_Model> findAll();
    // WRITE
    //public void save(Token_Model token);
    //public void update(Token_Model token);

    // DELETE
    public void deleteById(String tokenId);
}