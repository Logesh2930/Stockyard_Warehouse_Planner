public class ConsoleAlert implements AlertService {
    public void notifyOrder(PurchaseOrder order){System.out.println("LOW STOCK ALERT: "+order);}
}
