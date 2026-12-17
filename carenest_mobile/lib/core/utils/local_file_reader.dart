import 'local_file_reader_io.dart'
    if (dart.library.js_interop) 'local_file_reader_web.dart' as platform;

Future<List<int>?> readLocalFileBytes(String path) =>
    platform.readLocalFileBytes(path);
