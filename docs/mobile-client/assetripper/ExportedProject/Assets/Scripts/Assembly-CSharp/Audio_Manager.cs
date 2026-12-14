using UnityEngine;

public class Audio_Manager : MonoBehaviour
{
	[Header("UI")]
	public AudioSource MenuClick_Audio;

	public AudioSource PlayerBuy_Audio;

	public AudioSource PlayerCancel_Audio;

	public AudioSource PlayerSelect_Audio;

	public AudioSource Upgrade_Audio;

	[Header("Game")]
	public AudioSource Consumable_Audio;

	public AudioSource Impact_Audio;

	public AudioSource Lose_Audio;

	public AudioSource Shape_Audio;

	[Header("Music")]
	public AudioSource BackGroundMusic_Audio;

	private float lastImpactTime;

	[Header("Values")]
	[Range(0f, 1f)]
	public float backgroundMusicVolume;

	private void Awake()
	{
		Audio_Init();
		InitBackGroundMusic();
	}

	private void Audio_Init()
	{
		bool flag = PlayerPrefs_Settings.LoadSoundSetUp();
		bool flag2 = PlayerPrefs_Settings.LoadMusicSetUp();
		if (flag)
		{
			SetAudioListernerVolume(1f);
		}
		else
		{
			SetAudioListernerVolume(0f);
		}
		if (flag2)
		{
			SetBackGroundMusicVolume(backgroundMusicVolume);
		}
		else
		{
			SetBackGroundMusicVolume(0f);
		}
	}

	public void SetAudioListernerVolume(float value)
	{
		AudioListener.volume = value;
	}

	public void MenuClick()
	{
		MenuClick_Audio.Play();
	}

	public void PlayerBuy()
	{
		PlayerBuy_Audio.Play();
	}

	public void PlayerCancel()
	{
		PlayerCancel_Audio.Play();
	}

	public void PlayerSelect()
	{
		PlayerSelect_Audio.Play();
	}

	public void Upgrade()
	{
		Upgrade_Audio.Play();
	}

	public void Shape()
	{
		Shape_Audio.Play();
	}

	public void Consumable()
	{
		PlayerSelect_Audio.Play();
	}

	public void Impact()
	{
		if (Time.time - lastImpactTime >= 0.5f)
		{
			lastImpactTime = Time.time;
			Impact_Audio.Play();
		}
	}

	public void Lose()
	{
		Lose_Audio.Play();
	}

	private void InitBackGroundMusic()
	{
		BackGroundMusic_Audio.ignoreListenerVolume = true;
		BackGroundMusic_Audio.Play();
	}

	public void SetBackGroundMusicVolume(float value)
	{
		BackGroundMusic_Audio.volume = value;
	}
}
