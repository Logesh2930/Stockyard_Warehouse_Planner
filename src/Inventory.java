import java.util.*;
public class Inventory {
    private final Map<String,ProductStock> products=new LinkedHashMap<>();
    private final List<PurchaseOrder> orders=new ArrayList<>();
    private final AlertService alerts;
    public Inventory(AlertService alerts){this.alerts=alerts;}
    public void add(ProductStock p){if(products.containsKey(p.getId())) throw new IllegalArgumentException("Duplicate ID"); products.put(p.getId(),p); check(p);}
    public ProductStock find(String id){ProductStock p=products.get(id);if(p==null)throw new IllegalArgumentException("Unknown product");return p;}
    public void issue(String id,int n){ProductStock p=find(id);p.issue(n);check(p);}
    public void receive(String id,int n){ProductStock p=find(id);p.receive(n);check(p);}
    private void check(ProductStock p){
        if(!p.isLow())return;
        for(PurchaseOrder o:orders)if(!o.isReceived() && o.getProductId().equals(p.getId()))return;
        PurchaseOrder o=new PurchaseOrder(orders.size()+1,p.getId(),p.reorderQuantity());orders.add(o);alerts.notifyOrder(o);
    }
    public void receiveOrder(int id){for(PurchaseOrder o:orders)if(o.getId()==id){if(o.isReceived())throw new IllegalArgumentException("Already received");ProductStock p=find(o.getProductId());p.receive(o.getQuantity());o.markReceived();check(p);return;}throw new IllegalArgumentException("Unknown order");}
    public List<PurchaseOrder> getOrders(){return Collections.unmodifiableList(orders);}
    public Collection<ProductStock> getProducts(){return Collections.unmodifiableCollection(products.values());}
}
