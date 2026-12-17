import 'package:flutter/material.dart';

import 'package:carenest_mobile/app.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await ApiClient.instance.loadCachedBaseUrl();
  await CareNestSession.instance.restoreFromCache(verifyWithServer: false);
  runApp(const CareNestApp(requireServerConnectFirst: true));
}
