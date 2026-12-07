public class ProductStock {
    private final String id, name;
    private int quantity;
    private final int threshold, target;
    public ProductStock(String id, String name, int quantity, int threshold, int target) {
        if(id.trim().isEmpty() || name.trim().isEmpty() || quantity<0 || threshold<1 || target<threshold) throw new IllegalArgumentException("Invalid product details");
        this.id=id; this.name=name; this.quantity=quantity; this.threshold=threshold; this.target=target;
    }
    public String getId(){return id;}
    public String getName(){return name;}
    public int getQuantity(){return quantity;}
    public int getThreshold(){return threshold;}
    public int getTarget(){return target;}
    public int reorderQuantity(){return target-quantity;}
    public boolean isLow(){return quantity<threshold;}
    public void receive(int n){if(n<=0 || n>Integer.MAX_VALUE-quantity) throw new IllegalArgumentException("Invalid receipt"); quantity+=n;}
    public void issue(int n){if(n<=0 || n>quantity) throw new IllegalArgumentException("Invalid issue quantity"); quantity-=n;}
    public String toString(){return id+" | "+name+" | stock="+quantity+" | threshold="+threshold;}
}
