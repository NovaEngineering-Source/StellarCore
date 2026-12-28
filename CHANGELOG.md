# 1.6.14

- The server now reuses memory when deciding which chunks to update.
- When the server is busy, it uses fewer threads to pick blocks for random ticks.
- IC2 now distributes power in a consistent order, even when network calculations finish out of order.
