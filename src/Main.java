import java.util.Scanner;
public class Main {
    static Scanner sc=new Scanner(System.in);
    static String ask(String prompt){System.out.print(prompt+": ");return sc.nextLine().trim();}
    static int num(String prompt){return Integer.parseInt(ask(prompt));}
    public static void main(String[] args){
        Inventory inv=new Inventory(new ConsoleAlert());
        while(true){System.out.println("\n1. Add product\n2. Issue stock\n3. Receive stock\n4. View inventory\n5. View orders\n6. Receive purchase order\n7. Exit");
            if(!sc.hasNextLine())return;
            try{switch(num("Choice")){
                case 1: inv.add(new ProductStock(ask("ID"),ask("Name"),num("Quantity"),num("Threshold"),num("Target stock")));break;
                case 2: inv.issue(ask("ID"),num("Units"));break;
                case 3: inv.receive(ask("ID"),num("Units"));break;
                case 4: inv.getProducts().forEach(System.out::println);break;
                case 5: inv.getOrders().forEach(System.out::println);break;
                case 6: inv.receiveOrder(num("Order number"));break;
                case 7:return;
                default:System.out.println("Invalid choice");
            }}catch(IllegalArgumentException e){System.out.println("Error: "+e.getMessage());}
        }
    }
}
