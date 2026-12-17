Future<bool> verifyCareNestServerBaseUrl(String baseUrl) async => true;

Future<String?> discoverCareNestServerBaseUrl({
  String? cachedUrl,
  String? envUrl,
  String? publicUrl,
  int port = 8080,
}) async {
  if (envUrl != null && envUrl.trim().isNotEmpty) return envUrl.trim();
  if (cachedUrl != null && cachedUrl.trim().isNotEmpty) return cachedUrl.trim();
  if (publicUrl != null && publicUrl.trim().isNotEmpty) return publicUrl.trim();
  return 'http://localhost:$port/api/v1';
}
