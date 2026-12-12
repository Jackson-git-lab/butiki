package ci.butiki.payments.jeko;

public record Transfer(String id, String reference, OperationStatus status, Money amount, Money fees) {}
