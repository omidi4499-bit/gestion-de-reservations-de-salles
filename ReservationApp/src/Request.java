import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

public class Request implements Serializable {
    private static final long serialVersionUID = 1L;
    private String action;
    private Map<String, Object> params = new HashMap<>();

    public Request(String action) {
        this.action = action;
    }

    public String getAction() { return action; }
    public void put(String key, Object value) { params.put(key, value); }
    public Object get(String key) { return params.get(key); }
}