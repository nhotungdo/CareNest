import 'package:flutter/material.dart';

import 'package:carenest_mobile/app.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await CareNestSession.instance.restoreFromCache();
  runApp(const CareNestApp());
}
