# PaymentService

Spring Boot service that creates Razorpay payment links for orders and tracks their status through verified, idempotent webhooks.

## How it works

1. `POST /payments/link` creates a Razorpay payment link for an order and saves a `PENDING` payment.
   If the order already has a pending payment, the existing link is returned instead of creating a duplicate.
2. The customer pays using the link.
3. Razorpay calls `POST /payments/webhook`. The service:
   - verifies the `X-Razorpay-Signature` header with the webhook secret and rejects unsigned or tampered requests (401),
   - maps `payment_link.paid` / `expired` / `cancelled` to `SUCCESS` / `EXPIRED` / `FAILED`,
   - ignores repeated events for a payment that is no longer `PENDING` (Razorpay can deliver an event more than once).

Razorpay is behind a `PaymentGateway` interface, so the business logic is unit-tested without calling Razorpay
and another provider could be added without changing the service.

## API

`POST /payments/link`
```json
{
  "orderId": "order-1001",
  "amount": 49900,
  "description": "Order #1001",
  "customerName": "Asha",
  "customerPhone": "9999999999",
  "customerEmail": "asha@example.com"
}
```
`amount` is in paise (49900 = Rs 499.00). Returns `201` with `paymentId`, `orderId`, `status` and `paymentUrl`.

## Configuration

Set these environment variables (never commit real values):

| Variable | Purpose |
|---|---|
| `DB_URL` | JDBC URL, default `jdbc:mysql://localhost:3306/ecomm_payments` |
| `DB_USER`, `DB_PASSWORD` | Database credentials |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` | Razorpay API keys (test mode keys for local use) |
| `RAZORPAY_WEBHOOK_SECRET` | Secret configured for the webhook in the Razorpay dashboard |

## Run

```bash
./mvnw clean test          # unit tests, no database needed
./mvnw spring-boot:run     # needs MySQL and the variables above
```

To receive webhooks locally, expose the port with a tunnel (for example ngrok) and register
`https://<tunnel>/payments/webhook` in the Razorpay dashboard with the `payment_link.*` events.

## Possible next steps
- Publish a `PaymentCompleted` event (e.g. Kafka) so the order service reacts asynchronously.
- Optimistic locking (`@Version`) to guard against two webhook deliveries processed at the same moment.
- A scheduled reconciliation job that checks pending payments against Razorpay in case a webhook is missed.
