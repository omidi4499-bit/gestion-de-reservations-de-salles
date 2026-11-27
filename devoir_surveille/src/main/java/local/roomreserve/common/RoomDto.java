package local.roomreserve.common;

import java.io.Serializable;

public final class RoomDto implements Serializable {
    private static final long serialVersionUID = 1L;
    public int id;
    public String type;
    public int capacity;
    public boolean available;

    public RoomDto() {}
    public RoomDto(int id, String type, int capacity, boolean available) {
        this.id = id;
        this.type = type;
        this.capacity = capacity;
        this.available = available;
    }
}
