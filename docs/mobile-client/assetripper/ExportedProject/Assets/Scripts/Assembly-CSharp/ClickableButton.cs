using UnityEngine;
using UnityEngine.EventSystems;

public class ClickableButton : MonoBehaviour, IPointerDownHandler, IEventSystemHandler
{
	public UpgradeType type;

	private GameController gameController;

	private Audio_Manager audio_Manager;

	private void Awake()
	{
		gameController = GameObject.FindGameObjectWithTag("GameController").GetComponent<GameController>();
		audio_Manager = GameObject.FindWithTag("Audio_Manager").GetComponent<Audio_Manager>();
	}

	public void OnPointerDown(PointerEventData eventData)
	{
		gameController.playerReferencesManager.upgradeManager.Upgrade(type);
		audio_Manager.Upgrade();
	}
}
