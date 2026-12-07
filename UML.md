```mermaid
classDiagram
Inventory *-- ProductStock
Inventory *-- PurchaseOrder
Inventory --> AlertService
AlertService <|.. ConsoleAlert
Main --> Inventory
class ProductStock {
  -int quantity
  -int threshold
  -int target
  +issue(int)
  +receive(int)
  +isLow() boolean
}
class PurchaseOrder {
  -int id
  -int quantity
  -boolean received
  +markReceived()
}
class Inventory {
  +add(ProductStock)
  +issue(String,int)
  +receive(String,int)
  +receiveOrder(int)
}
class AlertService {
  <<interface>>
  +notifyOrder(PurchaseOrder)
}
```
