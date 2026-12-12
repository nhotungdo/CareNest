/// Bộ phân loại ý định giọng nói tiếng Việt thuần cho Smartwatch rảnh tay (UC-15, UC-17, UC-23).
enum WatchVerifyIntent {
  safe,
  needHelp,
  unknown,
}

abstract final class WatchVoiceIntent {
  /// Chuẩn hóa chuỗi tiếng Việt về chữ thường không dấu để nhận diện ổn định kể cả khi STT mất dấu.
  static String normalize(String raw) {
    final String lower = raw.toLowerCase().trim();
    const Map<String, String> map = <String, String>{
      'à': 'a', 'á': 'a', 'ả': 'a', 'ã': 'a', 'ạ': 'a',
      'ă': 'a', 'ằ': 'a', 'ắ': 'a', 'ẳ': 'a', 'ẵ': 'a', 'ặ': 'a',
      'â': 'a', 'ầ': 'a', 'ấ': 'a', 'ẩ': 'a', 'ẫ': 'a', 'ậ': 'a',
      'đ': 'd',
      'è': 'e', 'é': 'e', 'ẻ': 'e', 'ẽ': 'e', 'ẹ': 'e',
      'ê': 'e', 'ề': 'e', 'ế': 'e', 'ể': 'e', 'ễ': 'e', 'ệ': 'e',
      'ì': 'i', 'í': 'i', 'ỉ': 'i', 'ĩ': 'i', 'ị': 'i',
      'ò': 'o', 'ó': 'o', 'ỏ': 'o', 'õ': 'o', 'ọ': 'o',
      'ô': 'o', 'ồ': 'o', 'ố': 'o', 'ổ': 'o', 'ỗ': 'o', 'ộ': 'o',
      'ơ': 'o', 'ờ': 'o', 'ớ': 'o', 'ở': 'o', 'ỡ': 'o', 'ợ': 'o',
      'ù': 'u', 'ú': 'u', 'ủ': 'u', 'ũ': 'u', 'ụ': 'u',
      'ư': 'u', 'ừ': 'u', 'ứ': 'u', 'ử': 'u', 'ữ': 'u', 'ự': 'u',
      'ỳ': 'y', 'ý': 'y', 'ỷ': 'y', 'ỹ': 'y', 'ỵ': 'y',
    };
    final StringBuffer out = StringBuffer();
    for (int i = 0; i < lower.length; i++) {
      final String ch = lower[i];
      out.write(map[ch] ?? ch);
    }
    return out.toString().replaceAll(RegExp(r'\s+'), ' ').trim();
  }

  static const List<String> _sosKeywords = <String>[
    'cuu toi',
    'cuu voi',
    'cuu bac',
    'cap cuu',
    'giup toi',
    'giup bac',
    'goi 115',
    'goi cap cuu',
    'dau nguc',
    'kho tho',
    'bi nga',
    'toi nga',
    'te nga',
    'chong mat qua',
    'dot quy',
    'sos',
  ];

  static const List<String> _needHelpKeywords = <String>[
    'can giup',
    'giup',
    'cuu',
    'bi dau',
    'dau qua',
    'dau nguc',
    'dau tim',
    'dau dau',
    'dau bung',
    'dau chan',
    'dau lung',
    'met',
    'kho tho',
    'nga',
    'chong mat',
    'khong on',
    'chua on',
    'nguy hiem',
    'cap cuu',
    '115',
    'goi con',
    'goi nguoi nha',
    'te qua',
  ];

  static const List<String> _safeKeywords = <String>[
    'toi on',
    'bac on',
    'on roi',
    'khong sao',
    'binh thuong',
    'khoe',
    'bam nham',
    'nham thoi',
    'an toan',
    'van on',
    'ok',
  ];

  static const List<String> _endVoiceKeywords = <String>[
    'xong roi',
    'tat di',
    'ket thuc',
    'ngung di',
    'cam on chau',
    'thoi duoc roi',
  ];

  /// UC-15: Phát hiện từ khóa kích hoạt SOS khẩn cấp bằng giọng nói.
  static bool detectSosCommand(String raw) {
    final String norm = normalize(raw);
    if (norm.isEmpty) return false;
    return _sosKeywords.any((String k) => norm.contains(k));
  }

  /// UC-17: Phân loại câu trả lời xác minh 1 lần (ưu tiên bắt nguy cấp trước để đảm bảo an toàn).
  static WatchVerifyIntent classifyVerificationReply(String raw) {
    final String lower = raw.toLowerCase().trim();
    final String norm = normalize(raw);
    if (norm.isEmpty) return WatchVerifyIntent.unknown;
    if (lower.contains('đau') || _needHelpKeywords.any((String k) => norm.contains(k))) {
      return WatchVerifyIntent.needHelp;
    }
    if (_safeKeywords.any((String k) => norm.contains(k))) {
      return WatchVerifyIntent.safe;
    }
    return WatchVerifyIntent.unknown;
  }

  /// UC-23: Phát hiện người cao tuổi muốn kết thúc phiên nói chuyện với Staff.
  static bool isEndVoiceSupportPhrase(String raw) {
    final String norm = normalize(raw);
    if (norm.isEmpty) return false;
    return _endVoiceKeywords.any((String k) => norm.contains(k));
  }
}
