import 'package:flutter_test/flutter_test.dart';
import 'package:carenest_mobile/features/watch/watch_voice_intent.dart';

void main() {
  group('WatchVoiceIntent (Hands-Free UC-15, UC-17, UC-23)', () {
    test('detects Vietnamese SOS commands with and without accents', () {
      expect(WatchVoiceIntent.detectSosCommand('Cứu tôi với!'), isTrue);
      expect(WatchVoiceIntent.detectSosCommand('toi bi nga roi'), isTrue);
      expect(WatchVoiceIntent.detectSosCommand('Bác đau ngực khó thở quá'), isTrue);
      expect(WatchVoiceIntent.detectSosCommand('Gọi cấp cứu 115'), isTrue);
      expect(WatchVoiceIntent.detectSosCommand('Hôm nay trời đẹp quá'), isFalse);
    });

    test('classifies 1x verification replies safely (prioritizes emergency)', () {
      expect(
        WatchVoiceIntent.classifyVerificationReply('Tôi ổn, không sao đâu'),
        WatchVerifyIntent.safe,
      );
      expect(
        WatchVoiceIntent.classifyVerificationReply('toi bam nham thoi'),
        WatchVerifyIntent.safe,
      );
      expect(
        WatchVoiceIntent.classifyVerificationReply('Tôi không ổn, đau ngực quá'),
        WatchVerifyIntent.needHelp,
      );
      expect(
        WatchVoiceIntent.classifyVerificationReply('Cần giúp đỡ ngay'),
        WatchVerifyIntent.needHelp,
      );
      expect(
        WatchVoiceIntent.classifyVerificationReply('À ừm...'),
        WatchVerifyIntent.unknown,
      );
    });

    test('detects end-of-conversation phrases for UC-23', () {
      expect(WatchVoiceIntent.isEndVoiceSupportPhrase('Cảm ơn cháu nhé'), isTrue);
      expect(WatchVoiceIntent.isEndVoiceSupportPhrase('Xong rồi tắt đi'), isTrue);
      expect(WatchVoiceIntent.isEndVoiceSupportPhrase('Bác đang ngồi ở phòng khách'), isFalse);
    });
  });
}
