/// Stub cho Flutter Web (dùng fallback polling 5 giây trên HomeScreen).
void Function() subscribeAlertSse({
  required String baseUrl,
  required String token,
  required void Function(String eventType) onEvent,
}) {
  return () {};
}
