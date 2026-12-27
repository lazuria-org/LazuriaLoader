/** A ModLoaderMP spawn registration: the client entity id and whether the spawn names an owner. */
public class EntityTrackerEntry2 {
    public int entityId;
    public boolean entityHasOwner;

    public EntityTrackerEntry2(int entityId, boolean entityHasOwner) {
        this.entityId = entityId;
        this.entityHasOwner = entityHasOwner;
    }
}
