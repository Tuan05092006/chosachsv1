/* ===================================================
   MAIN.JS — Chợ Sách SV
   Dark Mode, Back-to-Top, Toast, Scroll Reveal,
   Scroll Progress, Image Preview, Password Strength
   =================================================== */

document.addEventListener('DOMContentLoaded', function () {

    /* ========================
       1. DARK MODE TOGGLE
       ======================== */
    const toggle = document.getElementById('darkModeToggle');
    const icon = document.getElementById('darkModeIcon');
    const root = document.documentElement;

    function applyTheme(theme) {
        root.setAttribute('data-theme', theme);
        if (icon) {
            icon.className = theme === 'dark' ? 'bi bi-sun-fill' : 'bi bi-moon-stars-fill';
        }
    }

    // Load saved theme
    const savedTheme = localStorage.getItem('theme') || 'light';
    applyTheme(savedTheme);

    if (toggle) {
        toggle.addEventListener('click', function () {
            const current = root.getAttribute('data-theme') || 'light';
            const next = current === 'dark' ? 'light' : 'dark';
            localStorage.setItem('theme', next);
            applyTheme(next);
        });
    }

    /* ========================
       1.1 COLOR THEME (XANH NGỌC / XANH LAM)
       ======================== */
    window.setColorTheme = function (color) {
        root.setAttribute('data-color', color);
        localStorage.setItem('theme-color', color);
        if (window.showToast) {
            showToast(color === 'teal' ? 'Đã chuyển nền sang Xanh Ngọc 💎' : 'Đã chuyển nền sang Xanh Lam 🌊', 'info');
        }
    };
    const savedColor = localStorage.getItem('theme-color') || 'teal';
    root.setAttribute('data-color', savedColor);

    /* ========================
       2. BACK TO TOP BUTTON
       ======================== */
    const backToTop = document.getElementById('backToTop');
    if (backToTop) {
        window.addEventListener('scroll', function () {
            if (window.scrollY > 300) {
                backToTop.classList.add('visible');
            } else {
                backToTop.classList.remove('visible');
            }
        });
        backToTop.addEventListener('click', function () {
            window.scrollTo({ top: 0, behavior: 'smooth' });
        });
    }

    /* ========================
       3. SCROLL PROGRESS BAR
       ======================== */
    const progressBar = document.getElementById('scroll-progress');
    if (progressBar) {
        window.addEventListener('scroll', function () {
            const scrollTop = document.documentElement.scrollTop || document.body.scrollTop;
            const scrollHeight = document.documentElement.scrollHeight - document.documentElement.clientHeight;
            const progress = (scrollTop / scrollHeight) * 100;
            progressBar.style.width = progress + '%';
        });
    }

    /* ========================
       4. SCROLL REVEAL ANIMATION
       ======================== */
    const revealElements = document.querySelectorAll('[data-reveal]');
    if (revealElements.length > 0) {
        const revealObserver = new IntersectionObserver(function (entries) {
            entries.forEach(function (entry, index) {
                if (entry.isIntersecting) {
                    const siblings = entry.target.parentElement ?
                        Array.from(entry.target.parentElement.children).filter(function(el) { return el.hasAttribute('data-reveal'); }) : [];
                    const siblingIndex = siblings.indexOf(entry.target);
                    const delay = siblingIndex >= 0 ? siblingIndex * 80 : 0;

                    setTimeout(function () {
                        entry.target.classList.add('revealed');
                    }, delay);
                    revealObserver.unobserve(entry.target);
                }
            });
        }, { threshold: 0.01, rootMargin: '50px 0px 50px 0px' });

        revealElements.forEach(function (el) {
            revealObserver.observe(el);
        });

        setTimeout(function() {
            revealElements.forEach(function(el) {
                el.classList.add('revealed');
            });
        }, 1000);
    }

    /* ========================
       5. TOAST NOTIFICATION
       ======================== */
    window.showToast = function (message, type) {
        type = type || 'success';
        const toastEl = document.getElementById('appToast');
        const toastMsg = document.getElementById('toastMessage');
        const toastIcon = document.getElementById('toastIcon');
        if (!toastEl || !toastMsg) return;

        toastMsg.textContent = message;
        toastEl.classList.remove('text-bg-success', 'text-bg-danger', 'text-bg-warning', 'text-bg-info');

        var iconClass = 'bi bi-check-circle-fill text-success fs-5';
        if (type === 'success') {
            toastEl.classList.add('text-bg-success');
            iconClass = 'bi bi-check-circle-fill fs-5';
        } else if (type === 'error') {
            toastEl.classList.add('text-bg-danger');
            iconClass = 'bi bi-exclamation-triangle-fill fs-5';
        } else if (type === 'warning') {
            toastEl.classList.add('text-bg-warning');
            iconClass = 'bi bi-exclamation-circle-fill fs-5';
        } else if (type === 'info') {
            toastEl.classList.add('text-bg-info');
            iconClass = 'bi bi-info-circle-fill fs-5';
        }
        if (toastIcon) toastIcon.className = iconClass;

        var toast = new bootstrap.Toast(toastEl, { delay: 3500 });
        toast.show();
    };

    // Auto-show toast from URL params
    const urlParams = new URLSearchParams(window.location.search);
    if (urlParams.has('contactSuccess')) {
        showToast('Tin nhắn đã được gửi thành công!', 'success');
    }
    if (urlParams.has('cartAdded') || urlParams.has('added')) {
        showToast('Đã thêm sách vào giỏ hàng thành công!', 'success');
    }
    if (urlParams.has('created')) {
        showToast('Đặt hàng thành công! Đơn hàng của bạn đã được ghi nhận.', 'success');
    }
    if (urlParams.get('cartError') === 'self_book') {
        showToast('Bạn không thể thêm sách do chính mình đăng bán vào giỏ!', 'warning');
    } else if (urlParams.get('cartError') === 'unavailable') {
        showToast('Sách này đã được bán hoặc không còn sẵn có!', 'warning');
    }

    /* ========================
       6. IMAGE PREVIEW (Add Book)
       ======================== */
    const imageUrlInput = document.getElementById('imageUrl');
    const imagePreview = document.getElementById('imagePreviewBox');
    if (imageUrlInput && imagePreview) {
        function updatePreview() {
            const url = imageUrlInput.value.trim();
            if (url) {
                imagePreview.innerHTML = '<img src="' + url + '" class="img-fluid rounded-3 shadow-sm" style="max-height:200px;object-fit:cover;" onerror="this.parentElement.innerHTML=\'<div class=text-muted><i class=bi bi-image-alt fs-1></i><br><small>Không thể tải ảnh</small></div>\'" />';
            } else {
                imagePreview.innerHTML = '<div class="text-muted"><i class="bi bi-image fs-1 opacity-50"></i><br><small>Xem trước ảnh bìa sách</small></div>';
            }
        }
        imageUrlInput.addEventListener('input', updatePreview);
        imageUrlInput.addEventListener('change', updatePreview);
        if (imageUrlInput.value) updatePreview();
    }

    /* ========================
       7. PASSWORD STRENGTH METER
       ======================== */
    const passwordInput = document.getElementById('passwordInput');
    const strengthBar = document.getElementById('passwordStrength');
    const strengthText = document.getElementById('passwordStrengthText');
    if (passwordInput && strengthBar) {
        passwordInput.addEventListener('input', function () {
            const val = this.value;
            let score = 0;
            if (val.length >= 6) score++;
            if (val.length >= 10) score++;
            if (/[A-Z]/.test(val)) score++;
            if (/[0-9]/.test(val)) score++;
            if (/[^A-Za-z0-9]/.test(val)) score++;

            const percent = Math.min(score * 20, 100);
            strengthBar.style.width = percent + '%';
            strengthBar.classList.remove('bg-danger', 'bg-warning', 'bg-success');

            if (percent <= 40) {
                strengthBar.classList.add('bg-danger');
                if (strengthText) strengthText.textContent = 'Yếu';
            } else if (percent <= 60) {
                strengthBar.classList.add('bg-warning');
                if (strengthText) strengthText.textContent = 'Trung bình';
            } else {
                strengthBar.classList.add('bg-success');
                if (strengthText) strengthText.textContent = 'Mạnh';
            }
        });
    }

    /* ========================
       8. FORM LOADING SPINNER
       ======================== */
    document.querySelectorAll('form[data-loading]').forEach(function (form) {
        form.addEventListener('submit', function () {
            const btn = form.querySelector('button[type="submit"]');
            if (btn) {
                btn.disabled = true;
                btn.innerHTML = '<span class="spinner-border spinner-border-sm me-2" role="status"></span>Đang xử lý...';
            }
        });
    });

    /* ========================
       9. NAVBAR SCROLL SHADOW
       ======================== */
    const navbar = document.querySelector('.navbar-custom');
    if (navbar) {
        window.addEventListener('scroll', function () {
            if (window.scrollY > 10) {
                navbar.classList.add('navbar-scrolled');
            } else {
                navbar.classList.remove('navbar-scrolled');
            }
        });
    }

    /* ========================
       10. LAZY LOAD IMAGES
       ======================== */
    document.querySelectorAll('img[data-src]').forEach(function (img) {
        var lazyObserver = new IntersectionObserver(function (entries) {
            entries.forEach(function (entry) {
                if (entry.isIntersecting) {
                    entry.target.src = entry.target.getAttribute('data-src');
                    entry.target.removeAttribute('data-src');
                    lazyObserver.unobserve(entry.target);
                }
            });
        });
        lazyObserver.observe(img);
    });

    /* ========================
       11. HERO TYPEWRITER EFFECT
       ======================== */
    var twEl = document.getElementById('hero-typewriter');
    if (twEl) {
        var words = ['Tặng miễn phí', 'Trao đổi nhanh', 'Tiết kiệm 70%', 'Kết nối sinh viên'];
        var wi = 0, ci = 0, isDeleting = false;
        function typeLoop() {
            var current = words[wi];
            twEl.textContent = isDeleting ? current.substring(0, ci--) : current.substring(0, ci++);
            var delay = isDeleting ? 55 : 100;
            if (!isDeleting && ci > current.length) { delay = 1600; isDeleting = true; }
            if (isDeleting && ci < 0)  { isDeleting = false; wi = (wi + 1) % words.length; ci = 0; delay = 350; }
            setTimeout(typeLoop, delay);
        }
        setTimeout(typeLoop, 800);
    }

    /* ========================
       12. ANIMATED NUMBER COUNTERS
       ======================== */
    var counters = document.querySelectorAll('[data-count="true"]');
    if (counters.length) {
        var counterObs = new IntersectionObserver(function(entries) {
            entries.forEach(function(entry) {
                if (entry.isIntersecting) {
                    var el = entry.target;
                    var target = parseInt(el.getAttribute('data-target'), 10) || 0;
                    var start = 0, duration = 1200, step = 16;
                    var increment = target / (duration / step);
                    var timer = setInterval(function() {
                        start += increment;
                        if (start >= target) { start = target; clearInterval(timer); }
                        el.textContent = Math.floor(start);
                    }, step);
                    counterObs.unobserve(el);
                }
            });
        }, { threshold: 0.3 });
        counters.forEach(function(c) { counterObs.observe(c); });
    }

    /* ========================
       13. HERO PROGRESS BAR
       ======================== */
    var progressFill = document.querySelector('.hero-progress-fill');
    if (progressFill) {
        var progObs = new IntersectionObserver(function(entries) {
            entries.forEach(function(entry) {
                if (entry.isIntersecting) {
                    var target = progressFill.getAttribute('data-target') || '70';
                    setTimeout(function() {
                        progressFill.style.width = target + '%';
                    }, 300);
                    progObs.unobserve(progressFill);
                }
            });
        }, { threshold: 0.5 });
        progObs.observe(progressFill);
    }

    /* ========================
       14. AUTO PAYMENT POLLING & LOCAL WEBHOOK TEST
       ======================== */
    window.startPaymentPolling = function (opts) {
        if (!opts || !opts.type || !opts.targetId) return null;
        var stopped = false;
        var since = opts.since || Date.now();
        var timer = setInterval(function () {
            if (stopped) {
                clearInterval(timer);
                return;
            }
            var url = '/api/payment/status?type=' + encodeURIComponent(opts.type)
                + '&targetId=' + encodeURIComponent(opts.targetId)
                + '&since=' + encodeURIComponent(since);
            fetch(url, { headers: { 'Accept': 'application/json' } })
                .then(function (r) { return r.json(); })
                .then(function (data) {
                    if (data && data.paid) {
                        stopped = true;
                        clearInterval(timer);
                        if (opts.statusBoxId) {
                            var st = document.getElementById(opts.statusBoxId);
                            if (st) st.classList.add('d-none');
                        }
                        if (opts.successBoxId) {
                            var sb = document.getElementById(opts.successBoxId);
                            if (sb) {
                                sb.classList.remove('d-none');
                                var msgEl = sb.querySelector('[data-success-msg]');
                                if (msgEl && data.message) msgEl.textContent = data.message;
                            }
                        }
                        if (window.showToast) {
                            showToast(data.message || 'Chuyển tiền thành công!', 'success');
                        }
                        if (typeof opts.onPaid === 'function') {
                            opts.onPaid(data);
                        } else if (opts.reloadOnPaid !== false) {
                            setTimeout(function () { window.location.reload(); }, 1800);
                        }
                    }
                })
                .catch(function () {});
        }, 3000);
        return function stopPolling() {
            stopped = true;
            clearInterval(timer);
        };
    };

    window.simulateLocalTransfer = function (content, amount, feedbackElId) {
        var params = new URLSearchParams();
        params.append('content', content || '');
        params.append('amount', String(amount || 0));
        return fetch('/api/payment/simulate-local', {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body: params.toString()
        })
            .then(function (r) { return r.json(); })
            .then(function (data) {
                var ok = data && data.success;
                if (window.showToast) {
                    showToast(data.message || (ok ? 'Chuyển tiền thành công!' : 'Không khớp mã giao dịch'), ok ? 'success' : 'warning');
                }
                if (feedbackElId) {
                    var el = document.getElementById(feedbackElId);
                    if (el) {
                        el.classList.remove('d-none', 'alert-success', 'alert-warning', 'alert-danger');
                        el.classList.add(ok ? 'alert-success' : 'alert-warning');
                        el.textContent = data.message || '';
                    }
                }
                return data;
            })
            .catch(function (err) {
                if (window.showToast) showToast('Lỗi gọi API giả lập local!', 'error');
                return { success: false, message: String(err) };
            });
    };

});
