package local.roomreserve.common;

import java.io.Serializable;

public final class UserDto implements Serializable {
    private static final long serialVersionUID = 1L;
    public int id;
    public String name;
    public String role;

    public UserDto() {}
    public UserDto(int id, String name, String role) {
        this.id = id;
        this.name = name;
        this.role = role;
    }
}
