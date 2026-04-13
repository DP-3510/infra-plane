package com.bridge.security;

import com.bridge.models.service.Collection_Model;
import com.bridge.models.service.DataBase_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ValidatePermission {

    public static boolean service(Optional<Service_Model> requestMakerService, String collectionName,
                                        Permissions_Model requiredPermission) {
        if (requestMakerService.isEmpty() || collectionName.isEmpty() || requiredPermission == null) return false;

        List<DataBase_Model> dataBases = requestMakerService.get().getDataBases();
        List<Collection_Model> collections = new ArrayList<>();
        List<Permissions_Model> permissions = new ArrayList<>();

        if (dataBases == null || dataBases.isEmpty()) return false;

        for (int i = 0; i < dataBases.size(); i++) {

            collections = dataBases.get(i).getCollections();
            if (collections == null || collections.isEmpty()) continue;

            for (int j = 0; j < collections.size(); j++) {

                Collection_Model collection = collections.get(j);
                if (collection == null || !collection.getCollectionName().equals(collectionName)) continue;

                permissions = collection.getPermissions();

                if (permissions == null) return false;
                return permissions.contains(requiredPermission);
            }
        }
        return false;
    }
}
