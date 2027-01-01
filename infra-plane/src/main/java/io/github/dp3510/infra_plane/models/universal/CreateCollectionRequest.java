package io.github.dp3510.infra_plane.models.universal;
// java
import java.util.List;
// mvn
import org.bson.Document;
// core
// sdk
// own

// optional request body of POST /infra-plane/universal/create-collection:
// {"indexes": [ {"keys": {<field>: <1|-1|"text"|"2dsphere"|"hashed"|...>},
//                "name": "...", "unique": true, "sparse": false,
//                "expireAfterSeconds": <long>} ]}
// every entry must carry a non-empty "keys" document; the remaining keys
// map onto IndexOptions (name/unique/sparse/expireAfterSeconds) and unknown
// keys are ignored. An absent or empty body creates the collection without
// extra indexes
public class CreateCollectionRequest {
    // VARIABLES
    private List<Document> indexes;

    // CONSTRUCTORS
    public CreateCollectionRequest(

    ) {}

    public CreateCollectionRequest(
            List<Document> indexes) {
        this.indexes = indexes;
    }

    // GETTERS & SETTERS
    public List<Document> getIndexes() { return this.indexes; }
    public void setIndexes(List<Document> indexes) { this.indexes = indexes; }
}
