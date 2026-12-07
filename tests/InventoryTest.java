public class InventoryTest {
    static int count=0;
    static void check(boolean b){if(!b)throw new AssertionError();System.out.println("PASS "+(++count));}
    public static void main(String[] args){Inventory i=new Inventory(o->{});i.add(new ProductStock("A","Bolts",10,5,20));i.issue("A",5);check(i.getOrders().isEmpty());i.issue("A",1);check(i.getOrders().size()==1 && i.getOrders().get(0).getQuantity()==16);i.issue("A",1);check(i.getOrders().size()==1);i.receiveOrder(1);check(i.find("A").getQuantity()==19 && i.getOrders().get(0).isReceived());try{i.issue("A",99);throw new AssertionError();}catch(IllegalArgumentException e){check(i.find("A").getQuantity()==19);}try{i.receiveOrder(1);throw new AssertionError();}catch(IllegalArgumentException e){check(true);}i.add(new ProductStock("B","Nuts",0,2,10));check(i.getOrders().size()==2);}
}
