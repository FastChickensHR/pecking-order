# Approving an expense claim

A neutral example of a process, written in Peck in [approving-an-expense-claim.peck](approving-an-expense-claim.peck) and drawn by the command.

![Approving an expense claim](approving-an-expense-claim.svg)

## Steps

<!-- steps:begin — written by the drawing command from approving-an-expense-claim.peck; do not edit between the markers -->
1. **Drafting** — The claim has been started.
   - **Discard the claim** can be done here and ends the process.
   - Whose turn: the person claiming.
   - Checklist, in order: Attach the receipts → Say what it was for.
   - **Submit the claim** enters **Submitted**.
2. **Submitted** — The claim waits for the approver.
   - **Remind the approver** can be done here and leaves the process in **Submitted**.
   - Whose turn: Their approver.
   - **Approve the claim** enters **Approved**.
   - Refusing — **Send it back** — returns the process to **Drafting**.
3. **Approved** — The approver has agreed to pay it.
   - Whose turn: Finance.
   - **Pay the claim** — a message to the bank — enters **Paid**.
4. **Paid** — The bank has confirmed the payment.
   - The bank answers here.
   - The end of this process.
<!-- steps:end -->

## Reminders

<!-- reminders:begin — written by the drawing command from approving-an-expense-claim.peck; do not edit between the markers -->
- **Not yet approved** — counts from the day **Submitted** begins; Their approver are reminded twice, each after longer than the last.
<!-- reminders:end -->
