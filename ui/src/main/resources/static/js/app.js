/*
 * Клиентская логика Read DX (jQuery 3).
 *  - опрос статуса обрабатываемого набора и перезагрузка страницы по завершении;
 *  - раскрытие подробностей по столбцу;
 *  - индикатор загрузки файла;
 *  - подтверждение удаления.
 */
(function ($) {
    'use strict';

    // --- Опрос статуса ---
    function startStatusPolling() {
        var $main = $('main[data-status-url]');
        if (!$main.length || String($main.data('active')) !== 'true') {
            return;
        }
        var url = $main.data('status-url');
        var interval = parseInt($main.data('poll-interval'), 10) || 2000;
        var lastStatus = null;

        var poll = function () {
            $.getJSON(url)
                .done(function (data) {
                    if (!data.active) {
                        window.location.reload();
                        return;
                    }
                    if (lastStatus !== null && data.status !== lastStatus) {
                        // Сменился этап — обновляем страницу, чтобы показать новые данные
                        window.location.reload();
                        return;
                    }
                    lastStatus = data.status;
                    $('.js-status-badge').text(data.label);
                    setTimeout(poll, interval);
                })
                .fail(function () {
                    // Сервис мог временно не ответить — пробуем реже
                    setTimeout(poll, interval * 3);
                });
        };
        setTimeout(poll, interval);
    }

    // --- Подробности по столбцу ---
    function initToggleRows() {
        $(document).on('click', '.js-toggle-row', function () {
            var $row = $(this);
            $($row.data('target')).toggleClass('d-none');
            $row.toggleClass('open');
        });
    }

    // --- Выбор файла и индикатор загрузки ---
    function initUploadForm() {
        $('.custom-file-input').on('change', function () {
            var name = this.files && this.files.length ? this.files[0].name : 'Выберите CSV-файл';
            $(this).next('.custom-file-label').text(name);
        });

        $('.js-upload-form').on('submit', function (event) {
            var form = this;
            if (!window.FormData || !window.XMLHttpRequest) {
                return; // старый браузер — обычная отправка формы
            }
            event.preventDefault();

            var $form = $(form);
            var $progress = $form.find('.js-upload-progress').removeClass('d-none');
            var $bar = $progress.find('.progress-bar');
            $form.find('button[type=submit]').prop('disabled', true).text('Загрузка…');

            var xhr = new XMLHttpRequest();
            xhr.open('POST', form.action);
            xhr.upload.addEventListener('progress', function (e) {
                if (e.lengthComputable) {
                    var percent = Math.round(e.loaded / e.total * 100);
                    $bar.css('width', percent + '%').text(percent + ' %');
                }
            });
            xhr.addEventListener('load', function () {
                // Контроллер отвечает перенаправлением; XHR следует ему сам
                window.location.href = xhr.responseURL || form.action;
            });
            xhr.addEventListener('error', function () {
                $form.find('button[type=submit]').prop('disabled', false).text('Загрузить и обработать');
                $progress.addClass('d-none');
                window.console && console.error('Ошибка сети при загрузке файла');
                $form.before('<div class="alert alert-danger">Не удалось отправить файл: ошибка сети</div>');
            });
            xhr.send(new FormData(form));
        });
    }

    // --- Подтверждение опасных действий ---
    function initConfirm() {
        $('form.js-confirm').on('submit', function (event) {
            if (!window.confirm($(this).data('confirm'))) {
                event.preventDefault();
            }
        });
    }

    // --- Автоотправка фильтра ---
    function initAutosubmit() {
        $('.js-autosubmit').on('change', function () {
            $(this).closest('form').submit();
        });
    }

    $(function () {
        startStatusPolling();
        initToggleRows();
        initUploadForm();
        initConfirm();
        initAutosubmit();
    });
})(jQuery);
