import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/auth/new_password_screen.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Màn hình nhập mã xác minh OTP gồm 6 chữ số ngẫu nhiên từ Terminal Visual Studio Code.
class SecurityPinScreen extends StatefulWidget {
  const SecurityPinScreen({
    super.key,
    this.phoneNumber = '0912345678',
    this.initialCountdownSeconds = 45,
    this.helperHint,
    this.onVerify,
    this.onResend,
  });

  /// Số điện thoại nhận mã hiển thị ở phần mô tả.
  final String phoneNumber;

  /// Số giây đếm ngược trước khi cho phép gửi lại mã.
  final int initialCountdownSeconds;

  /// Gợi ý hướng dẫn lấy mã OTP ngẫu nhiên trên Terminal Visual Studio Code.
  final String? helperHint;

  /// Callback khi người dùng nhập đủ 6 số và nhấn "Xác nhận mã".
  final FutureOr<void> Function(String pin)? onVerify;

  /// Callback khi người dùng nhấn gửi lại mã sau khi hết đếm ngược.
  final FutureOr<void> Function()? onResend;

  @override
  State<SecurityPinScreen> createState() => _SecurityPinScreenState();
}

class _SecurityPinScreenState extends State<SecurityPinScreen> {
  static const int _pinLength = 6;

  late final List<TextEditingController> _controllers;
  late final List<FocusNode> _focusNodes;
  Timer? _countdownTimer;
  late int _secondsRemaining;
  String? _errorText;
  bool _isSubmitting = false;

  @override
  void initState() {
    super.initState();
    _controllers = List<TextEditingController>.generate(
      _pinLength,
      (_) => TextEditingController(),
    );
    _focusNodes = List<FocusNode>.generate(_pinLength, (int index) {
      final FocusNode node = FocusNode(
        onKeyEvent: (FocusNode _, KeyEvent event) {
          if (event is KeyDownEvent &&
              event.logicalKey == LogicalKeyboardKey.backspace &&
              _controllers[index].text.isEmpty &&
              index > 0) {
            _controllers[index - 1].clear();
            _focusNodes[index - 1].requestFocus();
            setState(() => _errorText = null);
            return KeyEventResult.handled;
          }
          return KeyEventResult.ignored;
        },
      );
      node.addListener(() {
        if (mounted) {
          setState(() {});
        }
      });
      return node;
    });
    _startCountdown();
  }

  @override
  void dispose() {
    _countdownTimer?.cancel();
    for (final TextEditingController controller in _controllers) {
      controller.dispose();
    }
    for (final FocusNode node in _focusNodes) {
      node.dispose();
    }
    super.dispose();
  }

  void _startCountdown() {
    _countdownTimer?.cancel();
    _secondsRemaining = widget.initialCountdownSeconds;
    if (_secondsRemaining <= 0) {
      return;
    }

    _countdownTimer = Timer.periodic(const Duration(seconds: 1), (Timer timer) {
      if (!mounted) {
        timer.cancel();
        return;
      }
      if (_secondsRemaining <= 1) {
        setState(() => _secondsRemaining = 0);
        timer.cancel();
      } else {
        setState(() => _secondsRemaining--);
      }
    });
  }

  void _handleDigitChanged(int index, String rawValue) {
    final String digits = rawValue.replaceAll(RegExp(r'\D'), '');

    if (digits.length > 1) {
      int writePos = index;
      for (int i = 0; i < digits.length && writePos < _pinLength; i++) {
        _controllers[writePos].text = digits[i];
        writePos++;
      }
      if (writePos < _pinLength) {
        _focusNodes[writePos].requestFocus();
      } else {
        _focusNodes[_pinLength - 1].unfocus();
      }
    } else if (digits.length == 1) {
      _controllers[index].value = TextEditingValue(
        text: digits,
        selection: const TextSelection.collapsed(offset: 1),
      );
      if (index + 1 < _pinLength) {
        _focusNodes[index + 1].requestFocus();
      } else {
        _focusNodes[index].unfocus();
      }
    } else {
      _controllers[index].clear();
    }

    setState(() => _errorText = null);
  }

  String get _pinCode => _controllers.map((c) => c.text).join();

  Future<void> _handleVerify() async {
    if (_isSubmitting) return;
    FocusScope.of(context).unfocus();
    final String pin = _pinCode;
    if (pin.length < _pinLength) {
      setState(() {
        _errorText = 'Vui lòng nhập đủ 6 chữ số xác minh';
      });
      return;
    }

    if (widget.onVerify != null) {
      setState(() {
        _isSubmitting = true;
        _errorText = null;
      });
      try {
        await widget.onVerify!(pin);
      } on ApiException catch (e) {
        if (mounted) {
          setState(() => _errorText = e.message);
        }
      } catch (_) {
        if (mounted) {
          setState(() => _errorText = 'Mã OTP không hợp lệ hoặc đã hết hạn.');
        }
      } finally {
        if (mounted) {
          setState(() => _isSubmitting = false);
        }
      }
      return;
    }

    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => const NewPasswordScreen(),
      ),
    );
  }

  Future<void> _handleResend() async {
    if (_secondsRemaining > 0 || _isSubmitting) {
      return;
    }

    for (final TextEditingController controller in _controllers) {
      controller.clear();
    }
    setState(() {
      _errorText = null;
      _startCountdown();
    });
    _focusNodes.first.requestFocus();

    if (widget.onResend != null) {
      try {
        await widget.onResend!();
      } on ApiException catch (e) {
        if (mounted) {
          setState(() => _errorText = e.message);
        }
      }
      return;
    }

    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Text('Đã gửi lại mã xác minh tới ${widget.phoneNumber}.'),
          behavior: SnackBarBehavior.floating,
        ),
      );
  }

  Widget _buildPinBox(int index) {
    final TextEditingController controller = _controllers[index];
    final FocusNode focusNode = _focusNodes[index];
    final bool isActive = focusNode.hasFocus || controller.text.isNotEmpty;
    final Color borderColor = _errorText != null && controller.text.isEmpty
        ? Theme.of(context).colorScheme.error
        : (isActive ? AppColors.primary : AppColors.inputBorder);

    return Expanded(
      child: SizedBox(
        height: 50,
        child: TextField(
          controller: controller,
          focusNode: focusNode,
          keyboardType: TextInputType.number,
          textInputAction:
              index == _pinLength - 1 ? TextInputAction.done : TextInputAction.next,
          textAlign: TextAlign.center,
          maxLength: _pinLength,
          autofillHints: index == 0 ? const [AutofillHints.oneTimeCode] : null,
          inputFormatters: [FilteringTextInputFormatter.digitsOnly],
          cursorColor: AppColors.primary,
          style: const TextStyle(
            fontSize: 20,
            fontWeight: FontWeight.w700,
            color: AppColors.textPrimary,
          ),
          onTap: () {
            if (controller.text.isNotEmpty) {
              controller.selection = TextSelection(
                baseOffset: 0,
                extentOffset: controller.text.length,
              );
            }
          },
          onChanged: (String value) => _handleDigitChanged(index, value),
          onSubmitted: (_) {
            if (index == _pinLength - 1) {
              _handleVerify();
            }
          },
          decoration: InputDecoration(
            counterText: '',
            hintText: focusNode.hasFocus ? '' : '·',
            hintStyle: const TextStyle(
              fontSize: 20,
              fontWeight: FontWeight.w600,
              color: AppColors.hint,
            ),
            filled: true,
            fillColor: AppColors.card,
            contentPadding: EdgeInsets.zero,
            enabledBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(10),
              borderSide: BorderSide(
                color: borderColor,
                width: isActive ? 1.5 : 1,
              ),
            ),
            focusedBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(10),
              borderSide: const BorderSide(
                color: AppColors.primary,
                width: 1.5,
              ),
            ),
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return AuthFlowScaffold(
      badgeIcon: Icons.pin_outlined,
      title: 'Nhập mã xác minh',
      subtitle: Text.rich(
        TextSpan(
          children: [
            const TextSpan(text: 'Mã OTP gồm 6 số cho '),
            TextSpan(
              text: widget.phoneNumber,
              style: const TextStyle(
                fontWeight: FontWeight.w700,
                color: AppColors.textPrimary,
              ),
            ),
          ],
        ),
      ),
      cardChild: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          if (widget.helperHint != null) ...[
            Container(
              margin: const EdgeInsets.only(bottom: 14),
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
              decoration: BoxDecoration(
                color: AppColors.primaryLight,
                borderRadius: BorderRadius.circular(10),
              ),
              child: Row(
                children: [
                  const Icon(
                    Icons.terminal_rounded,
                    size: 18,
                    color: AppColors.primary,
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      widget.helperHint!,
                      style: const TextStyle(
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: AppColors.primary,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
          Row(
            children: List<Widget>.generate(_pinLength * 2 - 1, (int i) {
              if (i.isOdd) {
                return const SizedBox(width: 8);
              }
              return _buildPinBox(i ~/ 2);
            }),
          ),
          if (_errorText != null) ...[
            const SizedBox(height: 10),
            Text(
              _errorText!,
              style: TextStyle(
                fontSize: 12.5,
                color: Theme.of(context).colorScheme.error,
              ),
            ),
          ],
          const SizedBox(height: 18),
          AuthPrimaryButton(
            label: _isSubmitting ? 'Đang xác minh...' : 'Xác nhận mã',
            onPressed: _isSubmitting ? () {} : _handleVerify,
          ),
          const SizedBox(height: 16),
          Center(
            child: Wrap(
              alignment: WrapAlignment.center,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                const Text(
                  'Chưa nhận được mã? ',
                  style: TextStyle(
                    fontSize: 13.5,
                    fontWeight: FontWeight.w400,
                    color: AppColors.textSecondary,
                  ),
                ),
                GestureDetector(
                  onTap: _secondsRemaining == 0 ? _handleResend : null,
                  behavior: HitTestBehavior.opaque,
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 2),
                    child: Text(
                      _secondsRemaining > 0
                          ? 'Gửi lại sau ${_secondsRemaining}s'
                          : 'Gửi lại mã',
                      style: const TextStyle(
                        fontSize: 13.5,
                        fontWeight: FontWeight.w700,
                        color: AppColors.primary,
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
