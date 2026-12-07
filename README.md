# Stockyard — Warehouse Inventory & Auto-Reorder

Stockyard adds a responsive web dashboard to the existing Java warehouse planner. It includes a searchable inventory, stock issue and receipt forms, and a purchase-order register.

## Run the web app

From the project folder, with a Java JDK installed:

```sh
mkdir -p out
javac -d out src/*.java
java -cp out WebServer
```

Open [http://127.0.0.1:8080](http://127.0.0.1:8080). The server starts with six sample products and two pending orders. Use `java -cp out WebServer --empty` to start with no records, or pass a port number, for example `java -cp out WebServer 8090 --empty`.

### Warehouse workflow

1. **Add product** with a unique SKU, an opening quantity, a reorder threshold, and a target quantity.
2. **Issue stock** or **Receive stock** from Overview or Inventory. Stock strictly below threshold triggers a simulated purchase order for `target − on hand`, provided the product has no pending order.
3. Open **Purchase orders** and choose **Receive order**. The ordered units are added to stock, the order is closed, and the resulting quantity is checked again. Manual receipts leave pending purchase orders open.

The web server is local-only. Data lives in memory and resets when it stops. Purchase orders are simulated and are never submitted to suppliers.

## Console and tests

Run the original console menu with `java -cp out Main`.

```sh
javac -d out src/*.java tests/*.java
java -cp out InventoryTest
```

## Project report

[Stockyard Web Application Report (PDF)](Stockyard_Web_Application_Report.pdf) covers the project description, warehouse workflow, and screenshots of the running application.
# Stockyard_Warehouse_Planner
