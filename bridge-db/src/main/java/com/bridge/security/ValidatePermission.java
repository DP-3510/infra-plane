package com.bridge.security;

import com.bridge.models.service.Collection_Model;
import com.bridge.models.service.DataBase_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ValidatePermission {

    public static boolean service(Optional<Service_Model> requestMakerService, 
        Permissions_Model requiredPermission, String requiredDataBase, String requiredCollection
    ) {
        if (requestMakerService.isEmpty() || requiredPermission == null || 
        requiredDataBase.isBlank() || requiredCollection.isBlank()) return false;

        List<DataBase_Model> dataBases = requestMakerService.get().getDataBases();
        List<Collection_Model> collections = new ArrayList<>();
        
        if (dataBases == null || dataBases.isEmpty()) return false;

        for (int i = 0; i < dataBases.size(); i++) {
            if (dataBases.get(i).getDataBaseName().equals(requiredDataBase)) {
                collections = dataBases.get(i).getCollections();
                for (int j = 0; j < collections.size(); j++) {                    
                    if (collections.get(j).getCollectionName().equals(requiredCollection)) {
                        if (collections.get(j).getPermissions().contains(requiredPermission)) return true;
                    }
                }
            }

        }
        return false;
    }
}
