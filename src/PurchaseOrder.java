public class PurchaseOrder {
    private final int id, quantity;
    private final String productId;
    private boolean received;
    public PurchaseOrder(int id,String productId,int quantity){this.id=id;this.productId=productId;this.quantity=quantity;}
    public int getId(){return id;}
    public int getQuantity(){return quantity;}
    public String getProductId(){return productId;}
    public boolean isReceived(){return received;}
    public void markReceived(){received=true;}
    public String toString(){return "PO-"+id+" | "+productId+" | units="+quantity+" | "+(received?"RECEIVED":"PENDING");}
}
