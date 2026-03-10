package com.example.findnumbersgame

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.*
import androidx.core.content.ContextCompat
import com.example.findnumbersgame.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sharedPrefs: SharedPreferences

    // Данные игры
    private var numbers = mutableListOf<Int>()
    private var targetNumber = 1
    private var mistakes = 0
    private var timerRunning = false
    private var secondsElapsed = 0
    private var gameMode = GameMode.CLASSIC
    private var gridSize = 5

    // Для режима "Собери 10"
    private var selectedButton: Button? = null
    private var selectedNumber: Int? = null
    private var pairsFound = 0
    private var totalPairs = 0

    // Для режима "Угадай число"
    private var secretNumber = 0
    private var attempts = 0

    // Таймер
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var runnable: Runnable

    // Карта кнопок
    private val buttonMap = mutableMapOf<Button, Int>()

    // ============= РЕКОРДЫ ДЛЯ ВСЕХ РЕЖИМОВ =============
    private var bestTimeClassic = Int.MAX_VALUE  // Лучшее время для классики (ошибки < 5)
    private var bestPairs = 0                     // Лучшее количество пар для "Собери 10"
    private var bestTimeSum10 = Int.MAX_VALUE     // Лучшее время для "Собери 10" (при полном прохождении)
    private var bestAttempts = Int.MAX_VALUE       // Лучшее количество попыток для "Угадай число"

    enum class GameMode {
        CLASSIC, SUM_10, GUESS
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Инициализация SharedPreferences
        sharedPrefs = getSharedPreferences("game_prefs", Context.MODE_PRIVATE)

        // Загрузка рекордов
        loadRecords()

        setupModeButtons()
        setupVisualSettings()
        setupNewGame()

        binding.btnNewGame.setOnClickListener { setupNewGame() }

        // Долгое нажатие для сброса рекордов
        binding.btnNewGame.setOnLongClickListener {
            resetRecords()
            Toast.makeText(this, "Рекорды сброшены", Toast.LENGTH_SHORT).show()
            true
        }
    }

    private fun setupModeButtons() {
        binding.btnModeClassic.setOnClickListener {
            gameMode = GameMode.CLASSIC
            setupNewGame()
        }

        binding.btnModeSum10.setOnClickListener {
            gameMode = GameMode.SUM_10
            setupNewGame()
        }

        binding.btnModeGuess.setOnClickListener {
            gameMode = GameMode.GUESS
            setupNewGame()
        }
    }

    private fun setupVisualSettings() {
        // Настройка Spinner для тем
        val themes = arrayOf("Классическая (синяя)", "Тёмная", "Красная")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, themes)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerTheme.adapter = adapter

        binding.spinnerTheme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                applyTheme(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Настройка SeekBar для размера сетки
        binding.seekBarSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                gridSize = progress + 4 // 4, 5, 6
                if (gameMode != GameMode.GUESS) {
                    setupNewGame()
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun applyTheme(themeIndex: Int) {
        val colorPrimary = when (themeIndex) {
            0 -> ContextCompat.getColor(this, android.R.color.holo_blue_dark)
            1 -> ContextCompat.getColor(this, android.R.color.black)
            2 -> ContextCompat.getColor(this, android.R.color.holo_red_dark)
            else -> ContextCompat.getColor(this, android.R.color.holo_blue_dark)
        }

        binding.tvTitle.setTextColor(colorPrimary)
        binding.btnNewGame.setBackgroundColor(colorPrimary)

        when (gameMode) {
            GameMode.CLASSIC -> binding.btnModeClassic.setBackgroundColor(colorPrimary)
            GameMode.SUM_10 -> binding.btnModeSum10.setBackgroundColor(colorPrimary)
            GameMode.GUESS -> binding.btnModeGuess.setBackgroundColor(colorPrimary)
        }
    }

    private fun setupNewGame() {
        // Остановить таймер
        timerRunning = false
        handler.removeCallbacksAndMessages(null)

        // Сброс параметров
        targetNumber = if (gameMode == GameMode.CLASSIC) 1 else 0
        mistakes = 0
        secondsElapsed = 0
        pairsFound = 0
        selectedButton = null
        selectedNumber = null
        attempts = 0

        // Обновление UI в зависимости от режима
        updateUIMode()

        // Создание игрового поля
        when (gameMode) {
            GameMode.CLASSIC -> setupClassicMode()
            GameMode.SUM_10 -> setupSum10Mode()
            GameMode.GUESS -> setupGuessMode()
        }

        updateInfo()
        updateRecordsDisplay() // Показываем актуальные рекорды
        startTimer()
    }

    private fun updateUIMode() {
        binding.layoutVisualSettings.visibility = View.VISIBLE

        when (gameMode) {
            GameMode.CLASSIC -> {
                binding.gridGame.visibility = View.VISIBLE
                binding.layoutGuessMode.visibility = View.GONE
                binding.tvTitle.text = "КЛАССИКА 1-${gridSize * gridSize}"
            }
            GameMode.SUM_10 -> {
                binding.gridGame.visibility = View.VISIBLE
                binding.layoutGuessMode.visibility = View.GONE
                binding.tvTitle.text = "СОБЕРИ 10"
            }
            GameMode.GUESS -> {
                binding.gridGame.visibility = View.GONE
                binding.layoutGuessMode.visibility = View.VISIBLE
                binding.tvTitle.text = "УГАДАЙ ЧИСЛО"
                binding.layoutVisualSettings.visibility = View.GONE
            }
        }
    }

    private fun setupClassicMode() {
        val totalCells = gridSize * gridSize
        numbers = (1..totalCells).toMutableList()
        numbers.shuffle()

        binding.gridGame.removeAllViews()
        buttonMap.clear()

        binding.gridGame.columnCount = gridSize
        binding.gridGame.rowCount = gridSize

        for (i in numbers.indices) {
            val number = numbers[i]
            val button = Button(this)
            button.text = number.toString()
            button.textSize = 16f

            val params = GridLayout.LayoutParams()
            params.width = 0
            params.height = GridLayout.LayoutParams.WRAP_CONTENT
            params.columnSpec = GridLayout.spec(i % gridSize, 1f)
            params.rowSpec = GridLayout.spec(i / gridSize, 1f)
            params.setMargins(2, 2, 2, 2)
            button.layoutParams = params

            button.setOnClickListener { handleClassicClick(button, number) }
            binding.gridGame.addView(button)
            buttonMap[button] = number
        }
    }

    private fun setupSum10Mode() {
        val totalCells = gridSize * gridSize
        numbers = mutableListOf()
        repeat(totalCells) {
            numbers.add((1..9).random())
        }

        binding.gridGame.removeAllViews()
        buttonMap.clear()

        binding.gridGame.columnCount = gridSize
        binding.gridGame.rowCount = gridSize

        // Подсчет возможных пар
        totalPairs = totalCells / 2

        for (i in numbers.indices) {
            val number = numbers[i]
            val button = Button(this)
            button.text = number.toString()
            button.textSize = 16f

            val params = GridLayout.LayoutParams()
            params.width = 0
            params.height = GridLayout.LayoutParams.WRAP_CONTENT
            params.columnSpec = GridLayout.spec(i % gridSize, 1f)
            params.rowSpec = GridLayout.spec(i / gridSize, 1f)
            params.setMargins(2, 2, 2, 2)
            button.layoutParams = params

            button.setOnClickListener { handleSum10Click(button, number) }
            binding.gridGame.addView(button)
            buttonMap[button] = number
        }
    }

    private fun setupGuessMode() {
        secretNumber = (1..100).random()
        attempts = 0
        binding.tvGuessHint.text = "Число загадано (1-100)"
        binding.tvGuessResult.text = ""
        binding.editGuess.text.clear()
        binding.btnCheckGuess.setOnClickListener {
            handleGuessClick()
        }
    }

    private fun handleClassicClick(button: Button, number: Int) {
        if (!timerRunning || !button.isEnabled) return

        if (number == targetNumber) {
            // Верный ход
            button.isEnabled = false
            button.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_green_light))
            targetNumber++

            if (targetNumber > gridSize * gridSize) {
                // ПОБЕДА!
                timerRunning = false
                handler.removeCallbacksAndMessages(null)

                // Проверяем рекорд для классики
                checkClassicRecord()

                Toast.makeText(
                    this,
                    "Поздравляем! Время: ${formatTime(secondsElapsed)}, Ошибок: $mistakes",
                    Toast.LENGTH_LONG
                ).show()
            }
        } else {
            // Ошибка
            mistakes++
            button.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_red_light))
            button.postDelayed({
                button.setBackgroundResource(android.R.drawable.btn_default)
            }, 200)
        }
        updateInfo()
    }

    private fun handleSum10Click(button: Button, number: Int) {
        if (!timerRunning || !button.isEnabled) return

        if (selectedButton == null) {
            // Первое число в паре
            selectedButton = button
            selectedNumber = number
            button.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_orange_light))
        } else {
            // Второе число в паре
            if (selectedNumber!! + number == 10) {
                // Правильная пара
                selectedButton!!.isEnabled = false
                button.isEnabled = false
                selectedButton!!.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_green_light))
                button.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_green_light))
                pairsFound++

                if (pairsFound >= totalPairs) {
                    // ПОБЕДА!
                    timerRunning = false
                    handler.removeCallbacksAndMessages(null)

                    // Проверяем рекорд для "Собери 10"
                    checkSum10Record()

                    Toast.makeText(
                        this,
                        "Все пары найдены! Время: ${formatTime(secondsElapsed)}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                // Неправильная пара
                mistakes++
                button.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_red_light))
                selectedButton!!.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_red_light))

                button.postDelayed({
                    button.setBackgroundResource(android.R.drawable.btn_default)
                    selectedButton!!.setBackgroundResource(android.R.drawable.btn_default)
                }, 200)
            }

            // Сбрасываем выделение
            selectedButton = null
            selectedNumber = null
        }
        updateInfo()
    }

    private fun handleGuessClick() {
        val guessStr = binding.editGuess.text.toString()
        if (guessStr.isEmpty()) {
            Toast.makeText(this, "Введите число", Toast.LENGTH_SHORT).show()
            return
        }

        val guess = guessStr.toInt()
        attempts++

        when {
            guess < secretNumber -> {
                mistakes++
                binding.tvGuessResult.text = "Больше!"
                binding.tvGuessResult.setTextColor(ContextCompat.getColor(this, android.R.color.holo_orange_dark))
            }
            guess > secretNumber -> {
                mistakes++
                binding.tvGuessResult.text = "Меньше!"
                binding.tvGuessResult.setTextColor(ContextCompat.getColor(this, android.R.color.holo_orange_dark))
            }
            else -> {
                // Угадал! ПОБЕДА!
                timerRunning = false
                handler.removeCallbacksAndMessages(null)
                binding.tvGuessResult.text = "Поздравляю! Угадал за $attempts попыток!"
                binding.tvGuessResult.setTextColor(ContextCompat.getColor(this, android.R.color.holo_green_dark))

                // Проверяем рекорд для "Угадай число"
                checkGuessRecord()

                Toast.makeText(
                    this,
                    "Число угадано! Попыток: $attempts",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        updateInfo()
        binding.editGuess.text.clear()
    }

    // ============= МЕТОДЫ ДЛЯ РЕКОРДОВ (ВСЕ РЕЖИМЫ) =============

    // Загрузка всех рекордов из памяти
    private fun loadRecords() {
        bestTimeClassic = sharedPrefs.getInt("best_time_classic", Int.MAX_VALUE)
        bestPairs = sharedPrefs.getInt("best_pairs", 0)
        bestTimeSum10 = sharedPrefs.getInt("best_time_sum10", Int.MAX_VALUE)
        bestAttempts = sharedPrefs.getInt("best_attempts", Int.MAX_VALUE)

        // Обновляем отображение
        updateRecordsDisplay()

        println("=== ЗАГРУЗКА РЕКОРДОВ ===")
        println("Классика время: $bestTimeClassic")
        println("Собери 10 пары: $bestPairs, время: $bestTimeSum10")
        println("Угадай число попытки: $bestAttempts")
    }

    // Обновление отображения рекордов на экране
    private fun updateRecordsDisplay() {
        when (gameMode) {
            GameMode.CLASSIC -> {
                // Показываем лучшее время для классики
                binding.tvBestTime.text = if (bestTimeClassic != Int.MAX_VALUE) {
                    "Лучшее время: ${formatTime(bestTimeClassic)}"
                } else {
                    "Лучшее время: --:--"
                }
                binding.tvBestScore.text = "Рекорд: ${if (bestTimeClassic != Int.MAX_VALUE) formatTime(bestTimeClassic) else "нет"}"
            }
            GameMode.SUM_10 -> {
                // Показываем лучшие пары и время для "Собери 10"
                binding.tvBestTime.text = if (bestPairs > 0) {
                    "Лучшие пары: $bestPairs"
                } else {
                    "Лучшие пары: 0"
                }
                binding.tvBestScore.text = if (bestTimeSum10 != Int.MAX_VALUE) {
                    "Время: ${formatTime(bestTimeSum10)}"
                } else {
                    "Время: --:--"
                }
            }
            GameMode.GUESS -> {
                // Показываем лучшие попытки для "Угадай число"
                binding.tvBestTime.text = if (bestAttempts != Int.MAX_VALUE) {
                    "Лучшие попытки: $bestAttempts"
                } else {
                    "Лучшие попытки: --"
                }
                binding.tvBestScore.text = "Рекорд: ${if (bestAttempts != Int.MAX_VALUE) "$bestAttempts" else "нет"}"
            }
        }
    }

    // Проверка рекорда для КЛАССИЧЕСКОГО режима
    private fun checkClassicRecord() {
        println("=== ПРОВЕРКА РЕКОРДА КЛАССИКИ ===")
        println("Время: $secondsElapsed, Ошибки: $mistakes")
        println("Текущий рекорд: $bestTimeClassic")

        // Условие: ошибок меньше 5 И время лучше рекорда
        if (mistakes < 5 && secondsElapsed < bestTimeClassic) {
            println("НОВЫЙ РЕКОРД! Сохраняем...")

            bestTimeClassic = secondsElapsed

            with(sharedPrefs.edit()) {
                putInt("best_time_classic", bestTimeClassic)
                apply()
            }

            Toast.makeText(
                this,
                "🎉 НОВЫЙ РЕКОРД в Классике! Время: ${formatTime(secondsElapsed)}",
                Toast.LENGTH_LONG
            ).show()
        } else {
            println("Рекорд не побит")
            if (mistakes >= 5) println("Причина: слишком много ошибок ($mistakes)")
            if (secondsElapsed >= bestTimeClassic) println("Причина: время хуже рекорда")
        }

        updateRecordsDisplay()
    }

    // Проверка рекорда для режима "СОБЕРИ 10"
    private fun checkSum10Record() {
        println("=== ПРОВЕРКА РЕКОРДА SUM10 ===")
        println("Найдено пар: $pairsFound из $totalPairs, Время: $secondsElapsed")
        println("Текущий рекорд - Пары: $bestPairs, Время: ${formatTime(bestTimeSum10)}")

        var isNewRecord = false

        // Если нашли все пары (полная победа)
        if (pairsFound == totalPairs) {
            if (bestPairs < totalPairs) {
                // Первый раз прошли игру полностью
                bestPairs = totalPairs
                bestTimeSum10 = secondsElapsed
                isNewRecord = true
            } else if (secondsElapsed < bestTimeSum10) {
                // Улучшили время при полном прохождении
                bestTimeSum10 = secondsElapsed
                isNewRecord = true
            }
        }
        // Если не прошли полностью, но побили рекорд по количеству пар
        else if (pairsFound > bestPairs) {
            bestPairs = pairsFound
            bestTimeSum10 = secondsElapsed
            isNewRecord = true
        }

        if (isNewRecord) {
            println("НОВЫЙ РЕКОРД! Сохраняем...")

            with(sharedPrefs.edit()) {
                putInt("best_pairs", bestPairs)
                putInt("best_time_sum10", bestTimeSum10)
                apply()
            }

            Toast.makeText(
                this,
                "🎉 НОВЫЙ РЕКОРД в Собери 10! Пар: $bestPairs, Время: ${formatTime(bestTimeSum10)}",
                Toast.LENGTH_LONG
            ).show()
        }

        updateRecordsDisplay()
    }

    // Проверка рекорда для режима "УГАДАЙ ЧИСЛО"
    private fun checkGuessRecord() {
        println("=== ПРОВЕРКА РЕКОРДА УГАДАЙКА ===")
        println("Попыток: $attempts")
        println("Текущий рекорд: $bestAttempts")

        if (attempts < bestAttempts) {
            println("НОВЫЙ РЕКОРД! Сохраняем...")

            bestAttempts = attempts

            with(sharedPrefs.edit()) {
                putInt("best_attempts", bestAttempts)
                apply()
            }

            Toast.makeText(
                this,
                "🎉 НОВЫЙ РЕКОРД в Угадайке! Попыток: $attempts",
                Toast.LENGTH_LONG
            ).show()
        }

        updateRecordsDisplay()
    }

    // Сброс всех рекордов
    private fun resetRecords() {
        println("=== СБРОС ВСЕХ РЕКОРДОВ ===")

        // Очищаем SharedPreferences
        sharedPrefs.edit().clear().apply()

        // Сбрасываем переменные
        bestTimeClassic = Int.MAX_VALUE
        bestPairs = 0
        bestTimeSum10 = Int.MAX_VALUE
        bestAttempts = Int.MAX_VALUE

        // Обновляем экран
        updateRecordsDisplay()

        Toast.makeText(this, "Все рекорды сброшены", Toast.LENGTH_SHORT).show()
    }

    private fun updateInfo() {
        binding.tvTargetNumber.text = when (gameMode) {
            GameMode.CLASSIC -> targetNumber.toString()
            GameMode.SUM_10 -> "$pairsFound/$totalPairs"
            GameMode.GUESS -> "$attempts"
        }
        binding.tvMistakes.text = mistakes.toString()
        binding.tvTimer.text = formatTime(secondsElapsed)
    }

    private fun formatTime(sec: Int): String {
        if (sec == Int.MAX_VALUE) return "--:--"
        val minutes = sec / 60
        val seconds = sec % 60
        return String.format("%02d:%02d", minutes, seconds)
    }

    private fun startTimer() {
        timerRunning = true
        runnable = object : Runnable {
            override fun run() {
                if (timerRunning) {
                    secondsElapsed++
                    updateInfo()
                    handler.postDelayed(this, 1000)
                }
            }
        }
        handler.post(runnable)
    }
}