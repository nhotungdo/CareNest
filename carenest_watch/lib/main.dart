import 'package:flutter/material.dart';

import 'package:carenest_watch/watch_home_screen.dart';

void main() {
  runApp(const CareNestWatchApp());
}

class CareNestWatchApp extends StatelessWidget {
  const CareNestWatchApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'CareNest Watch',
      debugShowCheckedModeBanner: false,
      theme: ThemeData.dark(useMaterial3: true),
      home: const WatchHomeScreen(),
    );
  }
}
