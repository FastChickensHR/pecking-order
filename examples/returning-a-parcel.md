# Returning a parcel

A neutral example of a process, written in Peck in [returning-a-parcel.peck](returning-a-parcel.peck) and drawn by the command.

![Returning a parcel](returning-a-parcel.svg)

## Steps

<!-- steps:begin — written by the drawing command from returning-a-parcel.json; do not edit between the markers -->
1. **Asked** — The customer has asked to send something back.
   - **Cancel the return** can be done here and ends the process.
   - **Decline the return** can be done here and ends the process.
   - Whose turn: Customer support.
   - Checklist, in order: Check it was bought in the last 30 days.
   - **Approve the return** enters **Approved**.
2. **Approved** — Support has agreed to take it back.
   - Whose turn: Customer support.
   - **Book a collection** — a message to the courier — enters **Collection booked**.
3. **Collection booked** — The courier has been booked to collect the parcel.
   - The courier answers here.
   - **Change the collection day** can be done here and leaves the process in **Collection booked**.
   - It can also end here, in a way nobody chose: **The courier could not find the address**.
   - Whose turn: Customer support.
   - **The parcel arrived back** — an answer from the courier — enters **Refunded**.
4. **Refunded** — The money is back with the customer.
   - The end of this process.
<!-- steps:end -->

## Reminders

<!-- reminders:begin — written by the drawing command from returning-a-parcel.json; do not edit between the markers -->
- **Not yet collected** — counts from the day **Collection booked** begins; Customer support are reminded twice, each after longer than the last.
<!-- reminders:end -->
